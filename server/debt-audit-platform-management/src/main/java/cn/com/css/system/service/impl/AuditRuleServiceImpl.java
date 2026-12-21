package cn.com.css.system.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.dto.AuditAnalysisVO;
import cn.com.css.system.dto.AuditDisposalSaveRequest;
import cn.com.css.system.dto.AuditDisposalVO;
import cn.com.css.system.dto.AuditRuleEvalVO;
import cn.com.css.system.dto.AuditRuleHitVO;
import cn.com.css.system.dto.AuditRuleSaveRequest;
import cn.com.css.system.dto.AuditRuleVO;
import cn.com.css.system.dto.AuditSummaryVO;
import cn.com.css.system.entity.SysAuditRule;
import cn.com.css.system.mapper.AuditRuleMapper;
import cn.com.css.system.service.AuditDisposalService;
import cn.com.css.system.service.AuditInsightService;
import cn.com.css.system.service.AuditRuleService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * {@link AuditRuleService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class AuditRuleServiceImpl implements AuditRuleService {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Map<String, String> METRIC_LABELS = Map.of(
            "TOTAL", "日志总数",
            "FAIL_COUNT", "失败条数",
            "FAIL_RATE", "失败率(%)",
            "NIGHT_COUNT", "非工作时间条数",
            "OPERATOR_COUNT", "操作人数",
            "MODULE_COUNT", "行为域数");
    private static final Map<String, String> COMPARATOR_LABELS = Map.of(
            "GTE", "≥",
            "GT", ">",
            "LTE", "≤",
            "LT", "<",
            "EQ", "=");

    private final AuditRuleMapper auditRuleMapper;
    private final AuditInsightService auditInsightService;
    private final AuditDisposalService auditDisposalService;
    private final AuditService auditService;

    @Override
    public List<AuditRuleVO> list() {
        return auditRuleMapper.selectList(new LambdaQueryWrapper<SysAuditRule>()
                        .orderByDesc(SysAuditRule::getId))
                .stream()
                .map(this::toVO)
                .toList();
    }

    @Override
    public AuditRuleVO save(AuditRuleSaveRequest request) {
        String metric = normalize(request.getMetric());
        if (!METRIC_LABELS.containsKey(metric)) {
            throw new BizException("指标不受支持");
        }
        String comparator = normalize(request.getComparator());
        if (!COMPARATOR_LABELS.containsKey(comparator)) {
            throw new BizException("比较符不受支持");
        }
        String name = request.getName() == null ? "" : request.getName().trim();
        if (name.isEmpty()) {
            throw new BizException("规则名称不能为空");
        }

        boolean created = request.getId() == null;
        SysAuditRule entity;
        if (created) {
            entity = new SysAuditRule();
            entity.setCreatedBy(currentUsername());
            entity.setCreateTime(LocalDateTime.now());
        } else {
            entity = auditRuleMapper.selectById(request.getId());
            if (entity == null) {
                throw new BizException("规则不存在");
            }
        }
        entity.setName(name);
        entity.setMetric(metric);
        entity.setComparator(comparator);
        entity.setThreshold(request.getThreshold());
        entity.setEnabled(request.getEnabled() == null || request.getEnabled());
        entity.setUpdateTime(LocalDateTime.now());
        if (created) {
            auditRuleMapper.insert(entity);
        } else {
            auditRuleMapper.updateById(entity);
        }

        auditService.record("审计工作台", created ? "新增异常规则" : "更新异常规则",
                "sys_audit_rule", "SUCCESS",
                "规则：" + name + "；条件：" + conditionText(entity));
        return toVO(entity);
    }

    @Override
    public void remove(Long id) {
        SysAuditRule entity = id == null ? null : auditRuleMapper.selectById(id);
        if (entity == null) {
            throw new BizException("规则不存在");
        }
        auditRuleMapper.deleteById(id);
        auditService.record("审计工作台", "删除异常规则", "sys_audit_rule", "SUCCESS",
                "规则：" + entity.getName() + "；条件：" + conditionText(entity));
    }

    @Override
    public AuditRuleEvalVO evaluate(String startDate, String endDate) {
        List<SysAuditRule> rules = auditRuleMapper.selectList(new LambdaQueryWrapper<SysAuditRule>()
                .eq(SysAuditRule::getEnabled, true)
                .orderByDesc(SysAuditRule::getId));
        AuditAnalysisVO analysis = auditInsightService.analysis(null, null, null, null, startDate, endDate);
        AuditSummaryVO summary = analysis.getSummary();

        List<AuditRuleHitVO> hits = new ArrayList<>();
        long hitCount = 0;
        for (SysAuditRule rule : rules) {
            AuditRuleHitVO hit = evaluateRule(rule, summary);
            if (hit.isHit()) {
                hitCount++;
            }
            hits.add(hit);
        }

        AuditRuleEvalVO vo = new AuditRuleEvalVO();
        vo.setRangeLabel(analysis.getRangeLabel());
        vo.setEvaluatedCount(rules.size());
        vo.setHitCount(hitCount);
        vo.setHits(hits);
        vo.setNote("按当前区间的日志统计指标评估启用规则，仅提示不改变日志数据；"
                + (rules.isEmpty() ? "当前没有启用的自定义规则。" : "命中 " + hitCount + " 条，请结合关注清单与日志明细复核。"));
        return vo;
    }

    @Override
    public AuditDisposalVO followUp(Long id, String startDate, String endDate) {
        SysAuditRule rule = id == null ? null : auditRuleMapper.selectById(id);
        if (rule == null) {
            throw new BizException("规则不存在");
        }
        AuditAnalysisVO analysis = auditInsightService.analysis(null, null, null, null, startDate, endDate);
        AuditRuleHitVO hit = evaluateRule(rule, analysis.getSummary());
        if (!hit.isHit()) {
            throw new BizException("当前区间未命中该规则，无需登记跟进");
        }

        AuditDisposalSaveRequest request = new AuditDisposalSaveRequest();
        request.setModule("审计规则");
        request.setTarget("sys_audit_rule#" + rule.getId());
        request.setStatus(AuditDisposalService.STATUS_FOLLOW_UP);
        request.setRemark("规则命中：" + hit.getConditionText() + "；当前 " + hit.getMetricValue()
                + " / 阈值 " + hit.getThreshold() + "；区间 " + analysis.getRangeLabel());
        return auditDisposalService.save(request);
    }

    private AuditRuleHitVO evaluateRule(SysAuditRule rule, AuditSummaryVO summary) {
        double value = metricValue(rule.getMetric(), summary);
        AuditRuleHitVO hit = new AuditRuleHitVO();
        hit.setRuleId(rule.getId());
        hit.setName(rule.getName());
        hit.setMetricLabel(METRIC_LABELS.getOrDefault(rule.getMetric(), rule.getMetric()));
        hit.setConditionText(conditionText(rule));
        hit.setMetricValue(format(value));
        hit.setThreshold(formatThreshold(rule.getThreshold()));
        hit.setHit(compare(value, rule.getComparator(), rule.getThreshold()));
        return hit;
    }

    private double metricValue(String metric, AuditSummaryVO summary) {
        return switch (metric == null ? "" : metric) {
            case "TOTAL" -> summary.getTotal();
            case "FAIL_COUNT" -> summary.getFailCount();
            case "FAIL_RATE" -> summary.getTotal() == 0 ? 0
                    : round(summary.getFailCount() * 100.0 / summary.getTotal());
            case "NIGHT_COUNT" -> summary.getNightCount();
            case "OPERATOR_COUNT" -> summary.getOperatorCount();
            case "MODULE_COUNT" -> summary.getModuleCount();
            default -> 0;
        };
    }

    private boolean compare(double value, String comparator, BigDecimal threshold) {
        if (threshold == null) {
            return false;
        }
        int result = BigDecimal.valueOf(value).compareTo(threshold);
        return switch (comparator == null ? "" : comparator) {
            case "GTE" -> result >= 0;
            case "GT" -> result > 0;
            case "LTE" -> result <= 0;
            case "LT" -> result < 0;
            case "EQ" -> result == 0;
            default -> false;
        };
    }

    private AuditRuleVO toVO(SysAuditRule entity) {
        AuditRuleVO vo = new AuditRuleVO();
        vo.setId(entity.getId());
        vo.setName(entity.getName());
        vo.setMetric(entity.getMetric());
        vo.setMetricLabel(METRIC_LABELS.getOrDefault(entity.getMetric(), entity.getMetric()));
        vo.setComparator(entity.getComparator());
        vo.setComparatorLabel(COMPARATOR_LABELS.getOrDefault(entity.getComparator(), entity.getComparator()));
        vo.setThreshold(formatThreshold(entity.getThreshold()));
        vo.setEnabled(Boolean.TRUE.equals(entity.getEnabled()));
        vo.setConditionText(conditionText(entity));
        vo.setCreatedBy(entity.getCreatedBy());
        vo.setCreateTime(entity.getCreateTime() == null ? null : entity.getCreateTime().format(TIME));
        return vo;
    }

    private String conditionText(SysAuditRule entity) {
        return METRIC_LABELS.getOrDefault(entity.getMetric(), entity.getMetric()) + " "
                + COMPARATOR_LABELS.getOrDefault(entity.getComparator(), entity.getComparator()) + " "
                + formatThreshold(entity.getThreshold());
    }

    private String formatThreshold(BigDecimal value) {
        if (value == null) {
            return "0";
        }
        return value.stripTrailingZeros().toPlainString();
    }

    private String format(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString();
    }

    private double round(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private String currentUsername() {
        LoginUser user = CurrentUserHolder.getOrNull();
        return user == null ? "anonymous" : user.getUsername();
    }
}
