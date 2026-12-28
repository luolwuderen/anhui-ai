package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.ConclusionConfigVO;
import cn.com.css.biz.dto.ConclusionElemVO;
import cn.com.css.biz.dto.ConclusionPreviewRequest;
import cn.com.css.biz.dto.ConclusionPreviewVO;
import cn.com.css.biz.entity.BizRule;
import cn.com.css.biz.entity.BizRuleConclusionElem;
import cn.com.css.biz.entity.BizRuleConclusionItem;
import cn.com.css.biz.entity.BizRuleProjectRule;
import cn.com.css.biz.entity.BizRuleRiskRule;
import cn.com.css.biz.mapper.BizRuleConclusionElemMapper;
import cn.com.css.biz.mapper.BizRuleConclusionItemMapper;
import cn.com.css.biz.mapper.BizRuleMapper;
import cn.com.css.biz.mapper.BizRuleProjectRuleMapper;
import cn.com.css.biz.mapper.BizRuleRiskRuleMapper;
import cn.com.css.biz.service.ConclusionService;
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
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * {@link ConclusionService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class ConclusionServiceImpl implements ConclusionService {

    private static final String SCOPE_ITEM = BizRuleConclusionElem.SCOPE_ITEM;
    private static final String SCOPE_PROJECT = BizRuleConclusionElem.SCOPE_PROJECT;
    private static final String RISK_BACKUP = "LOW";
    private static final List<String> RISK_LEVELS = List.of("HIGH", "MID", "LOW");
    private static final Map<String, String> RISK_NAMES = Map.of(
            "HIGH", "高风险", "MID", "中风险", "LOW", "低风险");

    private final BizRuleConclusionElemMapper elemMapper;
    private final BizRuleConclusionItemMapper itemMapper;
    private final BizRuleProjectRuleMapper projectRuleMapper;
    private final BizRuleRiskRuleMapper riskRuleMapper;
    private final BizRuleMapper ruleMapper;
    private final ObjectMapper objectMapper;

    @Override
    public ConclusionConfigVO config() {
        ConclusionConfigVO vo = new ConclusionConfigVO();
        List<BizRuleConclusionElem> elems = elemMapper.selectList(
                new LambdaQueryWrapper<BizRuleConclusionElem>()
                        .orderByAsc(BizRuleConclusionElem::getSortNo)
                        .orderByAsc(BizRuleConclusionElem::getId));
        Map<Long, List<BizRuleConclusionItem>> items = new HashMap<>();
        itemMapper.selectList(new LambdaQueryWrapper<BizRuleConclusionItem>()
                        .orderByAsc(BizRuleConclusionItem::getSortNo)
                        .orderByAsc(BizRuleConclusionItem::getId))
                .forEach(item -> items.computeIfAbsent(item.getElemId(), key -> new ArrayList<>()).add(item));
        for (BizRuleConclusionElem elem : elems) {
            ConclusionElemVO elemVO = new ConclusionElemVO();
            elemVO.setId(elem.getId());
            elemVO.setScope(elem.getScope());
            elemVO.setCode(elem.getCode());
            elemVO.setName(elem.getName());
            elemVO.setElemType(elem.getElemType());
            elemVO.setRequired(elem.getRequired());
            elemVO.setDescription(elem.getDescription());
            elemVO.setPrompt(elem.getPrompt());
            elemVO.setTextTemplate(elem.getTextTemplate());
            elemVO.setShowFlag(elem.getShowFlag());
            elemVO.setSortNo(elem.getSortNo());
            elemVO.setStatus(elem.getStatus());
            elemVO.setItems(items.getOrDefault(elem.getId(), new ArrayList<>()));
            vo.getElems().add(elemVO);
        }
        vo.setProjectRules(projectRuleMapper.selectList(new LambdaQueryWrapper<BizRuleProjectRule>()
                .orderByAsc(BizRuleProjectRule::getSortNo)
                .orderByAsc(BizRuleProjectRule::getId)));
        vo.setRiskRules(riskRuleMapper.selectList(new LambdaQueryWrapper<BizRuleRiskRule>()
                .orderByAsc(BizRuleRiskRule::getSortNo)
                .orderByAsc(BizRuleRiskRule::getId)));
        vo.setRiskBackup(RISK_BACKUP);
        vo.setKeyRuleCodes(ruleMapper.selectList(new LambdaQueryWrapper<BizRule>()
                        .eq(BizRule::getIsKey, 1)
                        .eq(BizRule::getStatus, BizRule.STATUS_EFFECTIVE)
                        .orderByAsc(BizRule::getCode))
                .stream().map(BizRule::getCode).toList());
        return vo;
    }

    @Transactional
    @Override
    public ConclusionConfigVO save(ConclusionConfigVO config, String operator) {
        if (config == null) {
            throw new BizException("结论配置不能为空");
        }
        validateProjectRules(config);
        validateRiskRules(config);
        if (config.getElems() != null) {
            reconcileItemElems(config.getElems());
            for (ConclusionElemVO elemVO : config.getElems()) {
                saveElem(elemVO);
            }
        }
        projectRuleMapper.delete(new LambdaQueryWrapper<>());
        if (config.getProjectRules() != null) {
            int index = 1;
            for (BizRuleProjectRule rule : config.getProjectRules()) {
                rule.setId(null);
                rule.setJoinType(hasText(rule.getJoinType()) ? rule.getJoinType() : "AND");
                rule.setSortNo(rule.getSortNo() == null ? index : rule.getSortNo());
                rule.setIsBackup(rule.getIsBackup() == null ? 0 : rule.getIsBackup());
                rule.setEnabled(rule.getEnabled() == null ? 1 : rule.getEnabled());
                rule.setCreateTime(LocalDateTime.now());
                rule.setUpdateTime(LocalDateTime.now());
                projectRuleMapper.insert(rule);
                index++;
            }
        }
        riskRuleMapper.delete(new LambdaQueryWrapper<>());
        if (config.getRiskRules() != null) {
            int index = 1;
            for (BizRuleRiskRule rule : config.getRiskRules()) {
                rule.setId(null);
                rule.setSortNo(rule.getSortNo() == null ? index : rule.getSortNo());
                rule.setEnabled(rule.getEnabled() == null ? 1 : rule.getEnabled());
                rule.setCreateTime(LocalDateTime.now());
                riskRuleMapper.insert(rule);
                index++;
            }
        }
        return config();
    }

    @Override
    public ConclusionPreviewVO preview(ConclusionPreviewRequest request) {
        List<BizRuleProjectRule> projectRules = projectRuleMapper.selectList(
                new LambdaQueryWrapper<BizRuleProjectRule>()
                        .orderByAsc(BizRuleProjectRule::getSortNo)
                        .orderByAsc(BizRuleProjectRule::getId));
        List<BizRuleRiskRule> riskRules = riskRuleMapper.selectList(
                new LambdaQueryWrapper<BizRuleRiskRule>()
                        .orderByAsc(BizRuleRiskRule::getSortNo)
                        .orderByAsc(BizRuleRiskRule::getId));
        Map<String, BizRuleConclusionItem> projectItems = new LinkedHashMap<>();
        itemMapper.selectList(new LambdaQueryWrapper<BizRuleConclusionItem>()
                        .eq(BizRuleConclusionItem::getElemCode, "PRES"))
                .forEach(item -> projectItems.put(item.getCode(), item));

        Map<String, Integer> counts = new HashMap<>();
        counts.put("pass_cnt", request.getPassCnt());
        counts.put("fail_cnt", request.getFailCnt());
        counts.put("na_cnt", request.getNaCnt());

        String conclusion = null;
        String matchedRule = null;
        String backupConclusion = null;
        int index = 0;
        for (BizRuleProjectRule rule : projectRules) {
            if (!Integer.valueOf(1).equals(rule.getEnabled())) {
                continue;
            }
            if (Integer.valueOf(1).equals(rule.getIsBackup())) {
                backupConclusion = rule.getConclusion();
                continue;
            }
            index++;
            if (match(rule, counts)) {
                conclusion = rule.getConclusion();
                matchedRule = "第 " + index + " 条判定规则";
                break;
            }
        }
        if (conclusion == null) {
            conclusion = backupConclusion == null ? "PC-01" : backupConclusion;
            matchedRule = "兜底规则";
        }
        BizRuleConclusionItem projectItem = projectItems.get(conclusion);
        if (projectItem == null && !projectItems.isEmpty()) {
            projectItem = projectItems.values().iterator().next();
        }

        String riskLevel = RISK_BACKUP;
        for (BizRuleRiskRule rule : riskRules) {
            if (!Integer.valueOf(1).equals(rule.getEnabled())) {
                continue;
            }
            int threshold = rule.getThreshold() == null ? 0 : rule.getThreshold();
            if (compareOp(rule.getOp(), request.getKeyFailCnt(), threshold)) {
                riskLevel = rule.getRiskLevel();
                break;
            }
        }

        ConclusionPreviewVO vo = new ConclusionPreviewVO();
        vo.setProjectConclusion(conclusion);
        vo.setConclusionName(projectItem == null ? conclusion : projectItem.getName());
        vo.setRiskLevel(riskLevel);
        vo.setRiskLevelName(RISK_NAMES.getOrDefault(riskLevel, riskLevel));
        vo.setMatchedRule(matchedRule);
        vo.setMessage("通过 " + request.getPassCnt() + " / 不通过 " + request.getFailCnt()
                + " / 依据不足 " + request.getNaCnt() + "，关键规则不通过 " + request.getKeyFailCnt() + " 条");
        return vo;
    }

    // ============================================================
    // 内部方法
    // ============================================================
    private void reconcileItemElems(List<ConclusionElemVO> payloadElems) {
        List<BizRuleConclusionElem> existingItemElems = elemMapper.selectList(
                new LambdaQueryWrapper<BizRuleConclusionElem>()
                        .eq(BizRuleConclusionElem::getScope, SCOPE_ITEM));
        Set<String> retainedCodes = payloadElems.stream()
                .filter(elem -> SCOPE_ITEM.equals(elem.getScope()))
                .map(ConclusionElemVO::getCode)
                .filter(ConclusionServiceImpl::hasText)
                .collect(Collectors.toSet());
        List<Long> removedIds = existingItemElems.stream()
                .filter(elem -> !retainedCodes.contains(elem.getCode()))
                .map(BizRuleConclusionElem::getId)
                .toList();
        if (removedIds.isEmpty()) {
            return;
        }
        itemMapper.delete(new LambdaQueryWrapper<BizRuleConclusionItem>()
                .in(BizRuleConclusionItem::getElemId, removedIds));
        elemMapper.deleteBatchIds(removedIds);
    }

    private void saveElem(ConclusionElemVO elemVO) {
        BizRuleConclusionElem elem = elemVO.getId() == null ? null : elemMapper.selectById(elemVO.getId());
        if (elem == null) {
            elem = elemMapper.selectOne(new LambdaQueryWrapper<BizRuleConclusionElem>()
                    .eq(BizRuleConclusionElem::getScope, elemVO.getScope())
                    .eq(BizRuleConclusionElem::getCode, elemVO.getCode()));
        }
        if (elem == null) {
            elem = new BizRuleConclusionElem();
            elem.setScope(hasText(elemVO.getScope()) ? elemVO.getScope() : SCOPE_ITEM);
            elem.setCode(elemVO.getCode());
            elem.setCreateTime(LocalDateTime.now());
        }
        elem.setName(elemVO.getName());
        elem.setElemType(hasText(elemVO.getElemType()) ? elemVO.getElemType() : BizRuleConclusionElem.TYPE_TEXT);
        elem.setRequired(elemVO.getRequired() == null ? 0 : elemVO.getRequired());
        elem.setDescription(elemVO.getDescription());
        elem.setPrompt(elemVO.getPrompt());
        elem.setTextTemplate(elemVO.getTextTemplate());
        elem.setShowFlag(elemVO.getShowFlag() == null ? 0 : elemVO.getShowFlag());
        elem.setSortNo(elemVO.getSortNo() == null ? 0 : elemVO.getSortNo());
        elem.setStatus(hasText(elemVO.getStatus()) ? elemVO.getStatus() : "EFFECTIVE");
        elem.setUpdateTime(LocalDateTime.now());
        if (elem.getId() == null) {
            elemMapper.insert(elem);
        } else {
            elemMapper.updateById(elem);
        }
        itemMapper.delete(new LambdaQueryWrapper<BizRuleConclusionItem>()
                .eq(BizRuleConclusionItem::getElemId, elem.getId()));
        if (elemVO.getItems() == null) {
            return;
        }
        int index = 1;
        for (BizRuleConclusionItem item : elemVO.getItems()) {
            item.setId(null);
            item.setElemId(elem.getId());
            item.setElemCode(elem.getCode());
            item.setIsBackup(item.getIsBackup() == null ? 0 : item.getIsBackup());
            item.setSortNo(item.getSortNo() == null ? index : item.getSortNo());
            item.setStatus(hasText(item.getStatus()) ? item.getStatus() : "EFFECTIVE");
            item.setCreateTime(LocalDateTime.now());
            itemMapper.insert(item);
            index++;
        }
    }

    private void validateProjectRules(ConclusionConfigVO config) {
        List<BizRuleProjectRule> rules = config.getProjectRules() == null ? List.of() : config.getProjectRules();
        long backups = rules.stream().filter(rule -> Integer.valueOf(1).equals(rule.getIsBackup())).count();
        if (backups != 1) {
            throw new BizException("项目结论必须且只能配置一条兜底规则");
        }
        List<ConclusionElemVO> projectElems = config.getElems() == null ? List.of()
                : config.getElems().stream()
                .filter(elem -> SCOPE_PROJECT.equals(elem.getScope())).toList();
        List<String> codes = new ArrayList<>();
        projectElems.forEach(elem -> {
            if (elem.getItems() != null) {
                elem.getItems().forEach(item -> codes.add(item.getCode()));
            }
        });
        for (BizRuleProjectRule rule : rules) {
            if (!hasText(rule.getConclusion())) {
                throw new BizException("项目结论判定规则缺少结论取值");
            }
            if (!codes.isEmpty() && !codes.contains(rule.getConclusion())) {
                throw new BizException("判定规则结论「" + rule.getConclusion() + "」不在项目结论取值中");
            }
        }
        long enabled = rules.stream()
                .filter(rule -> Integer.valueOf(1).equals(rule.getEnabled())
                        && !Integer.valueOf(1).equals(rule.getIsBackup()))
                .count();
        if (enabled == 0) {
            throw new BizException("至少启用一条项目结论判定规则");
        }
    }

    private void validateRiskRules(ConclusionConfigVO config) {
        List<BizRuleRiskRule> rules = config.getRiskRules() == null ? List.of() : config.getRiskRules();
        long enabled = rules.stream().filter(rule -> Integer.valueOf(1).equals(rule.getEnabled())).count();
        if (enabled == 0) {
            throw new BizException("至少启用一条风险等级判定规则");
        }
        for (BizRuleRiskRule rule : rules) {
            if (rule.getThreshold() == null || rule.getThreshold() < 0) {
                throw new BizException("风险等级判定阈值须为非负整数");
            }
            if (!RISK_LEVELS.contains(rule.getRiskLevel())) {
                throw new BizException("风险等级「" + rule.getRiskLevel() + "」不在档位中");
            }
        }
    }

    private boolean match(BizRuleProjectRule rule, Map<String, Integer> counts) {
        List<Map<String, Object>> conditions = parseConditions(rule.getCondsJson());
        if (conditions.isEmpty()) {
            return false;
        }
        boolean and = !"OR".equalsIgnoreCase(rule.getJoinType());
        boolean result = and;
        for (Map<String, Object> condition : conditions) {
            String field = String.valueOf(condition.getOrDefault("field", "fail_cnt"));
            String op = String.valueOf(condition.getOrDefault("op", "GE"));
            int value = toInt(condition.get("value"));
            boolean hit = compareOp(op, counts.getOrDefault(field, 0), value);
            if (and && !hit) {
                return false;
            }
            if (!and && hit) {
                return true;
            }
            result = and ? result && hit : result || hit;
        }
        return result;
    }

    private boolean compareOp(String op, int left, int right) {
        if (op == null) {
            return false;
        }
        return switch (op.toUpperCase()) {
            case "EQ", "=", "==" -> left == right;
            case "NE", "!=", "<>" -> left != right;
            case "GT", ">" -> left > right;
            case "GE", ">=" -> left >= right;
            case "LT", "<" -> left < right;
            case "LE", "<=" -> left <= right;
            default -> false;
        };
    }

    private List<Map<String, Object>> parseConditions(String json) {
        if (!hasText(json)) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<Map<String, Object>>>() {
            });
        } catch (JsonProcessingException e) {
            throw new BizException("判定条件不是合法 JSON：" + e.getOriginalMessage());
        }
    }

    private int toInt(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
