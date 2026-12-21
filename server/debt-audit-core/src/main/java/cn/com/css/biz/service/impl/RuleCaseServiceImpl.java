package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.RuleCaseRunVO;
import cn.com.css.biz.dto.RuleEvalResult;
import cn.com.css.biz.entity.BizRule;
import cn.com.css.biz.entity.BizRuleCase;
import cn.com.css.biz.mapper.BizRuleCaseMapper;
import cn.com.css.biz.mapper.BizRuleMapper;
import cn.com.css.biz.queue.ResourceQueueService;
import cn.com.css.biz.rule.ExpressionException;
import cn.com.css.biz.rule.RuleExpressionEngine;
import cn.com.css.biz.service.RuleCaseService;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link RuleCaseService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class RuleCaseServiceImpl implements RuleCaseService {

    private static final List<String> CASE_TYPES = List.of(
            BizRuleCase.TYPE_POSITIVE, BizRuleCase.TYPE_NEGATIVE,
            BizRuleCase.TYPE_BOUNDARY, BizRuleCase.TYPE_INSUFFICIENT);

    private final BizRuleCaseMapper caseMapper;
    private final BizRuleMapper ruleMapper;
    private final RuleExpressionEngine expressionEngine;
    private final ObjectMapper objectMapper;
    private final ResourceQueueService queueService;

    @Override
    public List<BizRuleCase> list(Long ruleId) {
        return caseMapper.selectList(new LambdaQueryWrapper<BizRuleCase>()
                .eq(BizRuleCase::getRuleId, ruleId)
                .orderByAsc(BizRuleCase::getSortNo)
                .orderByAsc(BizRuleCase::getId));
    }

    @Transactional
    @Override
    public BizRuleCase create(Long ruleId, BizRuleCase request) {
        BizRule rule = getRule(ruleId);
        validate(request);
        BizRuleCase entity = new BizRuleCase();
        entity.setRuleId(ruleId);
        entity.setRuleCode(rule.getCode());
        entity.setCaseNo(hasText(request.getCaseNo()) ? request.getCaseNo().trim() : nextCaseNo(ruleId));
        entity.setCaseType(request.getCaseType());
        entity.setTitle(request.getTitle().trim());
        entity.setInputJson(request.getInputJson());
        entity.setExpectedConclusion(request.getExpectedConclusion());
        entity.setExpectedBasis(request.getExpectedBasis());
        int nextSort = request.getSortNo() != null ? request.getSortNo()
                : (int) (caseMapper.selectCount(new LambdaQueryWrapper<BizRuleCase>()
                .eq(BizRuleCase::getRuleId, ruleId)) + 1);
        entity.setSortNo(nextSort);
        entity.setCreateTime(LocalDateTime.now());
        entity.setUpdateTime(LocalDateTime.now());
        caseMapper.insert(entity);
        return entity;
    }

    @Transactional
    @Override
    public BizRuleCase update(Long id, BizRuleCase request) {
        BizRuleCase entity = getCase(id);
        validate(request);
        entity.setCaseType(request.getCaseType());
        entity.setTitle(request.getTitle().trim());
        entity.setInputJson(request.getInputJson());
        entity.setExpectedConclusion(request.getExpectedConclusion());
        entity.setExpectedBasis(request.getExpectedBasis());
        entity.setSortNo(request.getSortNo() == null ? entity.getSortNo() : request.getSortNo());
        entity.setUpdateTime(LocalDateTime.now());
        caseMapper.updateById(entity);
        return entity;
    }

    @Transactional
    @Override
    public void delete(Long id) {
        caseMapper.deleteById(id);
    }

    @Transactional
    @Override
    public RuleCaseRunVO.Summary runRule(Long ruleId) {
        return queueService.execute(ResourceQueueService.TYPE_RULE, () -> doRunRule(ruleId));
    }

    private RuleCaseRunVO.Summary doRunRule(Long ruleId) {
        BizRule rule = getRule(ruleId);
        List<BizRuleCase> cases = list(ruleId);
        RuleCaseRunVO.Summary summary = new RuleCaseRunVO.Summary();
        summary.setTotal(cases.size());
        for (BizRuleCase item : cases) {
            RuleCaseRunVO detail = execute(rule, item);
            if (detail.isPassed()) {
                summary.setPassed(summary.getPassed() + 1);
            } else {
                summary.setFailed(summary.getFailed() + 1);
            }
            summary.getDetails().add(detail);
            item.setLastConclusion(detail.getActualConclusion());
            item.setLastPass(detail.isPassed() ? 1 : 0);
            item.setLastRunTime(LocalDateTime.now());
            caseMapper.updateById(item);
        }
        return summary;
    }

    @Override
    public Map<String, Object> runAll() {
        return queueService.execute(ResourceQueueService.TYPE_RULE, this::doRunAll);
    }

    private Map<String, Object> doRunAll() {
        List<BizRuleCase> all = caseMapper.selectList(new LambdaQueryWrapper<BizRuleCase>()
                .orderByAsc(BizRuleCase::getRuleCode));
        Map<Long, List<BizRuleCase>> grouped = new LinkedHashMap<>();
        for (BizRuleCase item : all) {
            grouped.computeIfAbsent(item.getRuleId(), key -> new ArrayList<>()).add(item);
        }
        List<Map<String, Object>> rules = new ArrayList<>();
        int total = 0;
        int passed = 0;
        for (Map.Entry<Long, List<BizRuleCase>> entry : grouped.entrySet()) {
            BizRule rule = ruleMapper.selectById(entry.getKey());
            if (rule == null) {
                continue;
            }
            RuleCaseRunVO.Summary summary = new RuleCaseRunVO.Summary();
            summary.setTotal(entry.getValue().size());
            for (BizRuleCase item : entry.getValue()) {
                RuleCaseRunVO detail = execute(rule, item);
                if (detail.isPassed()) {
                    summary.setPassed(summary.getPassed() + 1);
                } else {
                    summary.setFailed(summary.getFailed() + 1);
                }
                summary.getDetails().add(detail);
                item.setLastConclusion(detail.getActualConclusion());
                item.setLastPass(detail.isPassed() ? 1 : 0);
                item.setLastRunTime(LocalDateTime.now());
                caseMapper.updateById(item);
            }
            total += summary.getTotal();
            passed += summary.getPassed();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("ruleCode", rule.getCode());
            row.put("ruleName", rule.getName());
            row.put("total", summary.getTotal());
            row.put("passed", summary.getPassed());
            row.put("failed", summary.getFailed());
            rules.add(row);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", total);
        result.put("passed", passed);
        result.put("failed", total - passed);
        result.put("rules", rules);
        return result;
    }

    private RuleCaseRunVO execute(BizRule rule, BizRuleCase item) {
        RuleCaseRunVO vo = new RuleCaseRunVO();
        vo.setCaseId(item.getId());
        vo.setCaseNo(item.getCaseNo());
        vo.setCaseType(item.getCaseType());
        vo.setTitle(item.getTitle());
        vo.setExpectedConclusion(item.getExpectedConclusion());
        vo.setRunTime(LocalDateTime.now());
        Map<String, Object> input = parseInput(item.getInputJson());
        String conclusion;
        String message;
        if (BizRule.TYPE_CODE.equals(rule.getRuleType())) {
            try {
                RuleEvalResult result = expressionEngine.evaluate(rule.getExpression(), input);
                conclusion = result.getConclusion();
                message = result.getMessage();
            } catch (ExpressionException e) {
                conclusion = RuleEvalResult.INSUFFICIENT;
                message = "用例执行失败：" + e.getMessage();
            }
        } else {
            Object mocked = input.get("conclusion");
            conclusion = mocked == null ? RuleEvalResult.INSUFFICIENT : String.valueOf(mocked);
            message = mocked == null ? "非代码规则需在样例数据中提供 conclusion 模拟执行结果"
                    : "按样例数据模拟执行，结论 " + conclusion;
        }
        vo.setActualConclusion(conclusion);
        vo.setMessage(message);
        vo.setPassed(item.getExpectedConclusion() != null
                && item.getExpectedConclusion().equals(conclusion));
        return vo;
    }

    private Map<String, Object> parseInput(String json) {
        if (!hasText(json)) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (JsonProcessingException e) {
            throw new BizException("用例样例数据不是合法 JSON：" + e.getOriginalMessage());
        }
    }

    private void validate(BizRuleCase request) {
        if (!hasText(request.getTitle())) {
            throw new BizException("请填写用例标题");
        }
        if (!CASE_TYPES.contains(request.getCaseType())) {
            throw new BizException("请选择用例类型");
        }
        if (!hasText(request.getExpectedConclusion())) {
            throw new BizException("请选择期望结论");
        }
    }

    private BizRule getRule(Long ruleId) {
        BizRule rule = ruleMapper.selectById(ruleId);
        if (rule == null) {
            throw new BizException("规则不存在或已删除");
        }
        return rule;
    }

    private BizRuleCase getCase(Long id) {
        BizRuleCase entity = caseMapper.selectById(id);
        if (entity == null) {
            throw new BizException("用例不存在或已删除");
        }
        return entity;
    }

    private String nextCaseNo(Long ruleId) {
        long count = caseMapper.selectCount(new LambdaQueryWrapper<BizRuleCase>()
                .eq(BizRuleCase::getRuleId, ruleId));
        return "CASE-" + (count + 1);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
