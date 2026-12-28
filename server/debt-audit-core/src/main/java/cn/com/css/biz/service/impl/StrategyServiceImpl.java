package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.RuleExcludeRequest;
import cn.com.css.biz.dto.StrategyResolveVO;
import cn.com.css.biz.dto.StrategySaveRequest;
import cn.com.css.biz.dto.StrategyVO;
import cn.com.css.biz.entity.BizProjectRuleExclude;
import cn.com.css.biz.entity.BizRule;
import cn.com.css.biz.entity.BizRuleStrategy;
import cn.com.css.biz.entity.BizRuleStrategyRel;
import cn.com.css.biz.mapper.BizProjectRuleExcludeMapper;
import cn.com.css.biz.mapper.BizRuleMapper;
import cn.com.css.biz.mapper.BizRuleStrategyMapper;
import cn.com.css.biz.mapper.BizRuleStrategyRelMapper;
import cn.com.css.biz.service.StrategyService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * {@link StrategyService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class StrategyServiceImpl implements StrategyService {

    private static final List<String> STRATEGY_STATUS = List.of(
            BizRuleStrategy.STATUS_EFFECTIVE, BizRuleStrategy.STATUS_DISABLED);

    private final BizRuleStrategyMapper strategyMapper;
    private final BizRuleStrategyRelMapper relMapper;
    private final BizRuleMapper ruleMapper;
    private final BizProjectRuleExcludeMapper excludeMapper;

    @Override
    public PageResult<StrategyVO> page(PageQuery query, String keyword, String analysisType, String status) {
        List<StrategyVO> all = listAll(keyword, analysisType, status);
        int from = (int) Math.min((query.safePageNum() - 1) * query.safePageSize(), all.size());
        int to = (int) Math.min(from + query.safePageSize(), all.size());
        return PageResult.of(all.size(), new ArrayList<>(all.subList(from, to)));
    }

    @Override
    public List<StrategyVO> listAll(String keyword, String analysisType, String status) {
        List<BizRuleStrategy> strategies = strategyMapper.selectList(new LambdaQueryWrapper<BizRuleStrategy>()
                .eq(hasText(status), BizRuleStrategy::getStatus, status)
                .orderByAsc(BizRuleStrategy::getId));
        List<StrategyVO> result = new ArrayList<>();
        for (BizRuleStrategy strategy : strategies) {
            List<BizRuleStrategyRel> rels = rels(strategy.getId());
            Map<Long, BizRule> rules = loadRules(rels);
            StrategyVO vo = new StrategyVO();
            vo.setStrategy(strategy);
            for (BizRuleStrategyRel rel : rels) {
                BizRule rule = rules.get(rel.getRuleId());
                if (rule != null) {
                    vo.getRules().add(toLite(rule));
                }
            }
            if (!matches(strategy, vo.getRules(), keyword, analysisType)) {
                continue;
            }
            result.add(vo);
        }
        return result;
    }

    @Override
    public StrategyVO detail(Long id) {
        BizRuleStrategy strategy = get(id);
        StrategyVO vo = new StrategyVO();
        vo.setStrategy(strategy);
        List<BizRuleStrategyRel> rels = rels(id);
        Map<Long, BizRule> rules = loadRules(rels);
        rels.forEach(rel -> {
            BizRule rule = rules.get(rel.getRuleId());
            if (rule != null) {
                vo.getRules().add(toLite(rule));
            }
        });
        return vo;
    }

    @Transactional
    @Override
    public BizRuleStrategy create(StrategySaveRequest request, String operator) {
        validate(request);
        BizRuleStrategy strategy = new BizRuleStrategy();
        apply(strategy, request);
        strategy.setCreatedBy(operator);
        strategy.setUpdatedBy(operator);
        strategy.setCreateTime(LocalDateTime.now());
        strategy.setUpdateTime(LocalDateTime.now());
        strategyMapper.insert(strategy);
        saveRels(strategy.getId(), request.getRuleIds());
        return strategy;
    }

    @Transactional
    @Override
    public BizRuleStrategy update(Long id, StrategySaveRequest request, String operator) {
        BizRuleStrategy strategy = get(id);
        validate(request);
        String status = strategy.getStatus();
        apply(strategy, request);
        if (!hasText(request.getStatus())) {
            strategy.setStatus(status);
        }
        strategy.setUpdatedBy(operator);
        strategy.setUpdateTime(LocalDateTime.now());
        strategyMapper.updateById(strategy);
        saveRels(id, request.getRuleIds());
        return strategy;
    }

    @Transactional
    @Override
    public BizRuleStrategy updateStatus(Long id, String status, String operator) {
        if (!STRATEGY_STATUS.contains(status)) {
            throw new BizException("不支持的策略状态：" + status);
        }
        BizRuleStrategy strategy = get(id);
        strategy.setStatus(status);
        strategy.setUpdatedBy(operator);
        strategy.setUpdateTime(LocalDateTime.now());
        strategyMapper.updateById(strategy);
        return strategy;
    }

    @Transactional
    @Override
    public void delete(Long id) {
        get(id);
        relMapper.delete(new LambdaQueryWrapper<BizRuleStrategyRel>()
                .eq(BizRuleStrategyRel::getStrategyId, id));
        strategyMapper.deleteById(id);
    }

    @Override
    public StrategyResolveVO resolve(String projectType, String fundField, Long projectId) {
        List<BizRuleStrategy> strategies = strategyMapper.selectList(
                new LambdaQueryWrapper<BizRuleStrategy>()
                        .eq(BizRuleStrategy::getStatus, BizRuleStrategy.STATUS_EFFECTIVE)
                        .orderByAsc(BizRuleStrategy::getId));
        StrategyResolveVO vo = new StrategyResolveVO();
        vo.setProjectType(projectType);
        vo.setFundField(fundField);

        Map<Long, BizRule> matched = new LinkedHashMap<>();
        for (BizRuleStrategy strategy : strategies) {
            if (!fieldMatches(strategy.getFundField(), fundField)) {
                continue;
            }
            if (!projectMatches(strategy.getProjectTypes(), projectType)) {
                continue;
            }
            vo.getStrategyNames().add(strategy.getName());
            for (BizRuleStrategyRel rel : rels(strategy.getId())) {
                BizRule rule = ruleMapper.selectById(rel.getRuleId());
                if (rule != null && BizRule.STATUS_EFFECTIVE.equals(rule.getStatus())) {
                    matched.putIfAbsent(rule.getId(), rule);
                }
            }
        }

        Map<Long, BizProjectRuleExclude> exclusions = new LinkedHashMap<>();
        if (projectId != null) {
            excludeMapper.selectList(new LambdaQueryWrapper<BizProjectRuleExclude>()
                            .eq(BizProjectRuleExclude::getProjectId, projectId)
                            .eq(BizProjectRuleExclude::getRestored, 0))
                    .forEach(item -> exclusions.put(item.getRuleId(), item));
        }
        List<BizRule> rules = new ArrayList<>(matched.values());
        rules.sort(Comparator.comparing(BizRule::getCode));
        for (BizRule rule : rules) {
            if (exclusions.containsKey(rule.getId())) {
                vo.getExcluded().add(exclusions.get(rule.getId()));
            } else {
                vo.getRules().add(toLite(rule));
            }
        }
        return vo;
    }

    @Transactional
    @Override
    public BizProjectRuleExclude exclude(RuleExcludeRequest request, String operator) {
        if (request.getRuleId() == null) {
            throw new BizException("请选择需要临时取消的规则");
        }
        if (!hasText(request.getReason())) {
            throw new BizException("请填写临时取消原因");
        }
        BizRule rule = ruleMapper.selectById(request.getRuleId());
        if (rule == null) {
            throw new BizException("规则不存在或已删除");
        }
        if (request.getProjectId() == null && !hasText(request.getProjectCode())) {
            throw new BizException("请指定项目");
        }
        Long exists = excludeMapper.selectCount(new LambdaQueryWrapper<BizProjectRuleExclude>()
                .eq(request.getProjectId() != null, BizProjectRuleExclude::getProjectId, request.getProjectId())
                .eq(BizProjectRuleExclude::getRuleId, request.getRuleId())
                .eq(BizProjectRuleExclude::getRestored, 0));
        if (exists != null && exists > 0) {
            throw new BizException("该项目已取消规则「" + rule.getCode() + "」，无需重复操作");
        }
        BizProjectRuleExclude entity = new BizProjectRuleExclude();
        entity.setProjectId(request.getProjectId());
        entity.setProjectCode(request.getProjectCode());
        entity.setProjectName(request.getProjectName());
        entity.setRuleId(rule.getId());
        entity.setRuleCode(rule.getCode());
        entity.setRuleName(rule.getName());
        entity.setReason(request.getReason().trim());
        entity.setOperator(operator);
        entity.setRestored(0);
        entity.setCreateTime(LocalDateTime.now());
        excludeMapper.insert(entity);
        return entity;
    }

    @Override
    public List<BizProjectRuleExclude> exclusions(Long projectId) {
        return excludeMapper.selectList(new LambdaQueryWrapper<BizProjectRuleExclude>()
                .eq(projectId != null, BizProjectRuleExclude::getProjectId, projectId)
                .eq(BizProjectRuleExclude::getRestored, 0)
                .orderByDesc(BizProjectRuleExclude::getId));
    }

    @Transactional
    @Override
    public void restore(Long id, String operator) {
        BizProjectRuleExclude entity = excludeMapper.selectById(id);
        if (entity == null) {
            throw new BizException("取消记录不存在");
        }
        entity.setRestored(1);
        entity.setRestoreBy(operator);
        entity.setRestoreTime(LocalDateTime.now());
        excludeMapper.updateById(entity);
    }

    // ============================================================
    // 内部方法
    // ============================================================
    private void validate(StrategySaveRequest request) {
        if (!hasText(request.getName())) {
            throw new BizException("策略名称不能为空");
        }
        if (request.getAnalysisTypes() == null || request.getAnalysisTypes().isEmpty()) {
            throw new BizException("请至少选择一种分析类型");
        }
        if (!BizRule.ANALYSIS_TYPES.containsAll(request.getAnalysisTypes())) {
            throw new BizException("不支持的分析类型：" + String.join(",", request.getAnalysisTypes()));
        }
        if (request.getRuleIds() == null || request.getRuleIds().isEmpty()) {
            throw new BizException("请至少关联一条规则");
        }
    }

    private void apply(BizRuleStrategy strategy, StrategySaveRequest request) {
        strategy.setName(request.getName().trim());
        strategy.setAnalysisTypes(String.join(",", request.getAnalysisTypes()));
        strategy.setFundField(request.getFundField());
        strategy.setProjectTypes(request.getProjectTypes() == null || request.getProjectTypes().isEmpty()
                ? null : String.join(",", request.getProjectTypes()));
        strategy.setStatus(hasText(request.getStatus()) ? request.getStatus() : BizRuleStrategy.STATUS_EFFECTIVE);
        strategy.setRemark(request.getRemark());
    }

    private void saveRels(Long strategyId, List<Long> ruleIds) {
        relMapper.delete(new LambdaQueryWrapper<BizRuleStrategyRel>()
                .eq(BizRuleStrategyRel::getStrategyId, strategyId));
        int index = 1;
        for (Long ruleId : ruleIds) {
            BizRule rule = ruleMapper.selectById(ruleId);
            if (rule == null) {
                continue;
            }
            BizRuleStrategyRel rel = new BizRuleStrategyRel();
            rel.setStrategyId(strategyId);
            rel.setRuleId(rule.getId());
            rel.setRuleCode(rule.getCode());
            rel.setSortNo(index++);
            relMapper.insert(rel);
        }
    }

    private List<BizRuleStrategyRel> rels(Long strategyId) {
        return relMapper.selectList(new LambdaQueryWrapper<BizRuleStrategyRel>()
                .eq(BizRuleStrategyRel::getStrategyId, strategyId)
                .orderByAsc(BizRuleStrategyRel::getSortNo)
                .orderByAsc(BizRuleStrategyRel::getId));
    }

    private BizRuleStrategy get(Long id) {
        BizRuleStrategy strategy = strategyMapper.selectById(id);
        if (strategy == null) {
            throw new BizException("策略不存在或已删除");
        }
        return strategy;
    }

    private boolean matches(BizRuleStrategy strategy, List<cn.com.css.biz.dto.RuleTreeVO.RuleLiteVO> rules,
                            String keyword, String analysisType) {
        String types = strategy.getAnalysisTypes() == null ? "" : strategy.getAnalysisTypes();
        if (hasText(analysisType) && !types.contains(analysisType)) {
            return false;
        }
        if (!hasText(keyword)) {
            return true;
        }
        if (strategy.getName().contains(keyword)) {
            return true;
        }
        return rules.stream().anyMatch(rule -> rule.getCode().contains(keyword)
                || (rule.getName() != null && rule.getName().contains(keyword)));
    }

    private Map<Long, BizRule> loadRules(List<BizRuleStrategyRel> rels) {
        Map<Long, BizRule> rules = new LinkedHashMap<>();
        if (rels.isEmpty()) {
            return rules;
        }
        ruleMapper.selectBatchIds(rels.stream().map(BizRuleStrategyRel::getRuleId).toList())
                .forEach(rule -> rules.put(rule.getId(), rule));
        return rules;
    }

    private boolean fieldMatches(String strategyField, String fundField) {
        if (!hasText(strategyField) || "ALL".equalsIgnoreCase(strategyField)) {
            return true;
        }
        return Objects.equals(strategyField, fundField);
    }

    private boolean projectMatches(String projectTypes, String projectType) {
        if (!hasText(projectTypes)) {
            return true;
        }
        for (String item : projectTypes.split(",")) {
            if (item.trim().equalsIgnoreCase(projectType)) {
                return true;
            }
        }
        return false;
    }

    private cn.com.css.biz.dto.RuleTreeVO.RuleLiteVO toLite(BizRule rule) {
        cn.com.css.biz.dto.RuleTreeVO.RuleLiteVO vo = new cn.com.css.biz.dto.RuleTreeVO.RuleLiteVO();
        vo.setId(rule.getId());
        vo.setCode(rule.getCode());
        vo.setName(rule.getName());
        vo.setL1(rule.getL1());
        vo.setL2(rule.getL2());
        vo.setAnalysisType(rule.getAnalysisType());
        vo.setRuleType(rule.getRuleType());
        vo.setStatus(rule.getStatus());
        vo.setIsKey(rule.getIsKey());
        vo.setVersionNo(rule.getVersionNo());
        return vo;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
