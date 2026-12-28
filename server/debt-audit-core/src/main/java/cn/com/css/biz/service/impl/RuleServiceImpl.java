package cn.com.css.biz.service.impl;

import cn.com.css.biz.ai.AiChatResult;
import cn.com.css.biz.ai.enums.AiChatScene;
import cn.com.css.biz.ai.exception.AiModelException;
import cn.com.css.biz.ai.AiModelGateway;
import cn.com.css.biz.ai.AiPromptDefaults;
import cn.com.css.biz.dto.AiTestResultVO;
import cn.com.css.biz.dto.RuleDetailVO;
import cn.com.css.biz.dto.RuleCategorySaveRequest;
import cn.com.css.biz.dto.RuleEvalResult;
import cn.com.css.biz.dto.RuleSaveRequest;
import cn.com.css.biz.dto.RuleTestResultVO;
import cn.com.css.biz.dto.RuleTreeVO;
import cn.com.css.biz.entity.BizAiPrompt;
import cn.com.css.biz.entity.BizRule;
import cn.com.css.biz.entity.BizRuleCategory;
import cn.com.css.biz.entity.BizRuleCase;
import cn.com.css.biz.entity.BizRuleOcrItem;
import cn.com.css.biz.entity.BizRuleSealItem;
import cn.com.css.biz.entity.BizRuleVersion;
import cn.com.css.biz.mapper.BizRuleCaseMapper;
import cn.com.css.biz.mapper.BizRuleCategoryMapper;
import cn.com.css.biz.mapper.BizRuleMapper;
import cn.com.css.biz.mapper.BizRuleOcrItemMapper;
import cn.com.css.biz.mapper.BizRuleSealItemMapper;
import cn.com.css.biz.mapper.BizRuleVersionMapper;
import cn.com.css.biz.queue.ResourceQueueService;
import cn.com.css.biz.rule.ExpressionException;
import cn.com.css.biz.rule.RuleExpressionEngine;
import cn.com.css.biz.service.AiPromptService;
import cn.com.css.biz.service.RuleService;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@link RuleService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class RuleServiceImpl implements RuleService {

    private static final List<String> ANALYSIS_ORDER = BizRule.ANALYSIS_TYPES;
    private static final List<String> RULE_TYPES = List.of(
            BizRule.TYPE_CODE, BizRule.TYPE_AI, BizRule.TYPE_SEAL);
    private static final List<String> RULE_STATUS = List.of(
            BizRule.STATUS_DRAFT, BizRule.STATUS_EFFECTIVE,
            BizRule.STATUS_DISABLED, BizRule.STATUS_ARCHIVED);

    private static final Map<String, String> STATUS_NAME = Map.of(
            BizRule.STATUS_DRAFT, "草稿",
            BizRule.STATUS_EFFECTIVE, "生效",
            BizRule.STATUS_DISABLED, "停用",
            BizRule.STATUS_ARCHIVED, "归档");

    private static final Pattern VERSION_PATTERN = Pattern.compile("^V(\\d+)\\.(\\d+)$");

    private final BizRuleMapper ruleMapper;
    private final BizRuleCategoryMapper categoryMapper;
    private final BizRuleSealItemMapper sealItemMapper;
    private final BizRuleOcrItemMapper ocrItemMapper;
    private final BizRuleVersionMapper versionMapper;
    private final BizRuleCaseMapper caseMapper;
    private final RuleExpressionEngine expressionEngine;
    private final ObjectMapper objectMapper;
    private final AiModelGateway aiGateway;
    private final AiPromptService promptService;
    private final ResourceQueueService queueService;

    @Override
    public RuleTreeVO tree(String keyword, String status) {
        List<BizRule> all = ruleMapper.selectList(new LambdaQueryWrapper<BizRule>()
                .orderByAsc(BizRule::getAnalysisType)
                .orderByAsc(BizRule::getCode));
        List<BizRule> filtered = all.stream()
                .filter(rule -> !hasText(status) || status.equals(rule.getStatus()))
                .filter(rule -> !hasText(keyword) || matchKeyword(rule, keyword.trim()))
                .toList();

        RuleTreeVO vo = new RuleTreeVO();
        vo.setTotal(all.size());
        vo.setEffective(count(all, BizRule.STATUS_EFFECTIVE));
        vo.setDisabled(count(all, BizRule.STATUS_DISABLED));
        vo.setDraft(count(all, BizRule.STATUS_DRAFT));
        vo.setArchived(count(all, BizRule.STATUS_ARCHIVED));

        List<String> types = new ArrayList<>(ANALYSIS_ORDER);
        all.stream().map(BizRule::getAnalysisType).filter(Objects::nonNull)
                .filter(type -> !types.contains(type)).distinct().forEach(types::add);
        for (String analysisType : types) {
            List<BizRule> groupRules = filtered.stream()
                    .filter(rule -> analysisType.equals(rule.getAnalysisType()))
                    .toList();
            if (groupRules.isEmpty() && hasText(keyword)) {
                continue;
            }
            RuleTreeVO.RuleGroupVO group = new RuleTreeVO.RuleGroupVO();
            group.setAnalysisType(analysisType);
            group.setTotal(groupRules.size());
            group.setEffective((int) groupRules.stream()
                    .filter(rule -> BizRule.STATUS_EFFECTIVE.equals(rule.getStatus())).count());
            group.setDisabled((int) groupRules.stream()
                    .filter(rule -> BizRule.STATUS_DISABLED.equals(rule.getStatus())).count());
            group.setDraft((int) groupRules.stream()
                    .filter(rule -> BizRule.STATUS_DRAFT.equals(rule.getStatus())).count());
            group.setArchived((int) groupRules.stream()
                    .filter(rule -> BizRule.STATUS_ARCHIVED.equals(rule.getStatus())).count());
            groupRules.forEach(rule -> group.getRules().add(toLite(rule)));
            vo.getGroups().add(group);
        }
        vo.setCategories(buildCategoryVOs(listCategories(), all));
        return vo;
    }

    @Override
    public List<RuleTreeVO.RuleLiteVO> options() {
        return ruleMapper.selectList(new LambdaQueryWrapper<BizRule>()
                        .orderByAsc(BizRule::getCode))
                .stream().map(this::toLite).toList();
    }

    @Override
    public List<RuleTreeVO.CategoryVO> categories() {
        return buildCategoryVOs(listCategories(), ruleMapper.selectList(null));
    }

    @Override
    @Transactional
    public BizRuleCategory createCategory(RuleCategorySaveRequest request, String operator) {
        String name = normalizeCategoryName(request);
        Long parentId = normalizeParentId(request == null ? null : request.getParentId());
        validateParentExists(parentId);
        validateSiblingName(parentId, name, null);

        BizRuleCategory category = new BizRuleCategory();
        category.setParentId(parentId);
        category.setCategoryCode(generateCategoryCode());
        category.setCategoryName(name);
        category.setSortNo(0);
        category.setCreatedBy(operator);
        category.setUpdatedBy(operator);
        LocalDateTime now = LocalDateTime.now();
        category.setCreateTime(now);
        category.setUpdateTime(now);
        categoryMapper.insert(category);
        return category;
    }

    @Override
    @Transactional
    public BizRuleCategory updateCategory(Long id, RuleCategorySaveRequest request, String operator) {
        BizRuleCategory existing = getCategory(id);
        String name = normalizeCategoryName(request);
        Long parentId = normalizeParentId(request == null ? null : request.getParentId());
        if (parentId.equals(id)) {
            throw new BizException("上级分类不能选择当前分类");
        }
        validateParentExists(parentId);
        validateNotDescendant(id, parentId);
        validateSiblingName(parentId, name, id);

        existing.setParentId(parentId);
        existing.setCategoryName(name);
        existing.setUpdatedBy(operator);
        existing.setUpdateTime(LocalDateTime.now());
        categoryMapper.updateById(existing);
        return existing;
    }

    @Override
    @Transactional
    public void deleteCategory(Long id, String operator) {
        BizRuleCategory category = getCategory(id);
        Long childCount = categoryMapper.selectCount(new LambdaQueryWrapper<BizRuleCategory>()
                .eq(BizRuleCategory::getParentId, id));
        if (childCount != null && childCount > 0) {
            throw new BizException("该分类下存在子分类，请先删除子分类");
        }
        Long ruleCount = ruleMapper.selectCount(new LambdaQueryWrapper<BizRule>()
                .eq(BizRule::getCategoryId, id));
        if (ruleCount != null && ruleCount > 0) {
            throw new BizException("该分类下仍有规则，请先调整规则分类后再删除");
        }
        categoryMapper.deleteById(category.getId());
    }

    @Override
    public RuleDetailVO detail(Long id) {
        BizRule rule = get(id);
        RuleDetailVO vo = new RuleDetailVO();
        vo.setRule(rule);
        vo.setSealItems(sealItemMapper.selectList(new LambdaQueryWrapper<BizRuleSealItem>()
                .eq(BizRuleSealItem::getRuleId, id)
                .orderByAsc(BizRuleSealItem::getSortNo)
                .orderByAsc(BizRuleSealItem::getId)));
        vo.setOcrItems(ocrItemMapper.selectList(new LambdaQueryWrapper<BizRuleOcrItem>()
                .eq(BizRuleOcrItem::getRuleId, id)
                .orderByAsc(BizRuleOcrItem::getSortNo)
                .orderByAsc(BizRuleOcrItem::getId)));
        List<BizRuleCase> cases = caseMapper.selectList(new LambdaQueryWrapper<BizRuleCase>()
                .eq(BizRuleCase::getRuleId, id)
                .orderByAsc(BizRuleCase::getSortNo)
                .orderByAsc(BizRuleCase::getId));
        vo.setCases(cases);
        vo.setCaseTotal(cases.size());
        return vo;
    }

    @Override
    public BizRule get(Long id) {
        BizRule rule = ruleMapper.selectById(id);
        if (rule == null) {
            throw new BizException("规则不存在或已删除");
        }
        return rule;
    }

    @Override
    public List<BizRule> findByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return ruleMapper.selectBatchIds(ids);
    }

    private BizRuleCategory getCategory(Long id) {
        if (id == null) {
            throw new BizException("规则分类不存在");
        }
        BizRuleCategory category = categoryMapper.selectById(id);
        if (category == null) {
            throw new BizException("规则分类不存在或已删除");
        }
        return category;
    }

    private List<BizRuleCategory> listCategories() {
        return categoryMapper.selectList(new LambdaQueryWrapper<BizRuleCategory>()
                .orderByAsc(BizRuleCategory::getSortNo)
                .orderByAsc(BizRuleCategory::getId));
    }

    private List<RuleTreeVO.CategoryVO> buildCategoryVOs(List<BizRuleCategory> categories,
                                                         List<BizRule> rules) {
        Map<Long, BizRuleCategory> categoryMap = new HashMap<>();
        categories.forEach(category -> categoryMap.put(category.getId(), category));

        Map<Long, Integer> counts = new HashMap<>();
        for (BizRule rule : rules) {
            Long currentId = rule.getCategoryId();
            Set<Long> guard = new HashSet<>();
            while (currentId != null && currentId > 0 && categoryMap.containsKey(currentId)
                    && guard.add(currentId)) {
                counts.merge(currentId, 1, Integer::sum);
                BizRuleCategory current = categoryMap.get(currentId);
                currentId = current.getParentId();
            }
        }

        List<RuleTreeVO.CategoryVO> result = new ArrayList<>();
        for (BizRuleCategory category : categories) {
            RuleTreeVO.CategoryVO vo = new RuleTreeVO.CategoryVO();
            vo.setId(category.getId());
            vo.setParentId(category.getParentId());
            vo.setCode(category.getCategoryCode());
            vo.setName(category.getCategoryName());
            vo.setSortNo(category.getSortNo());
            vo.setRuleCount(counts.getOrDefault(category.getId(), 0));
            result.add(vo);
        }
        return result;
    }

    private String normalizeCategoryName(RuleCategorySaveRequest request) {
        if (request == null || !hasText(request.getName())) {
            throw new BizException("分类名称不能为空");
        }
        String name = request.getName().trim();
        if (name.length() > 100) {
            throw new BizException("分类名称不能超过100个字符");
        }
        return name;
    }

    private Long normalizeParentId(Long parentId) {
        return parentId == null || parentId <= 0 ? 0L : parentId;
    }

    private void validateParentExists(Long parentId) {
        if (parentId != null && parentId > 0) {
            getCategory(parentId);
        }
    }

    private void validateSiblingName(Long parentId, String name, Long excludeId) {
        Long count = categoryMapper.selectCount(new LambdaQueryWrapper<BizRuleCategory>()
                .eq(BizRuleCategory::getParentId, normalizeParentId(parentId))
                .eq(BizRuleCategory::getCategoryName, name)
                .ne(excludeId != null, BizRuleCategory::getId, excludeId));
        if (count != null && count > 0) {
            throw new BizException("同一上级分类下已存在「" + name + "」");
        }
    }

    private void validateNotDescendant(Long categoryId, Long newParentId) {
        Long cursor = newParentId;
        Set<Long> guard = new HashSet<>();
        while (cursor != null && cursor > 0 && guard.add(cursor)) {
            if (cursor.equals(categoryId)) {
                throw new BizException("不能将分类移动到自身或其子分类下");
            }
            BizRuleCategory parent = categoryMapper.selectById(cursor);
            if (parent == null) {
                return;
            }
            cursor = parent.getParentId();
        }
    }

    private String generateCategoryCode() {
        for (int i = 0; i < 5; i++) {
            String code = "CUSTOM_" + UUID.randomUUID().toString().replace("-", "")
                    .substring(0, 16).toUpperCase();
            Long count = categoryMapper.selectCount(new LambdaQueryWrapper<BizRuleCategory>()
                    .eq(BizRuleCategory::getCategoryCode, code));
            if (count == null || count == 0) {
                return code;
            }
        }
        throw new BizException("分类编码生成失败，请重试");
    }

    @Transactional
    @Override
    public BizRule create(RuleSaveRequest request, String operator) {
        validate(request, null);
        RuleEvalResult test = testExpressionIfNeeded(request, null, false);
        BizRule rule = new BizRule();
        apply(rule, request);
        rule.setVersionNo("V1.0");
        rule.setCreatedBy(operator);
        rule.setUpdatedBy(operator);
        rule.setCreateTime(LocalDateTime.now());
        rule.setUpdateTime(LocalDateTime.now());
        applyTest(rule, test);
        ruleMapper.insert(rule);
        saveSealItems(rule, request);
        saveOcrItems(rule, request);
        recordVersion(rule, "新建规则，初始化 " + dataItemCount(rule) + " 项数据项", operator);
        return rule;
    }

    @Transactional
    @Override
    public BizRule update(Long id, RuleSaveRequest request, String operator) {
        BizRule existing = get(id);
        validate(request, id);
        boolean expressionChanged = !Objects.equals(trimToEmpty(existing.getExpression()),
                trimToEmpty(request.getExpression()));
        RuleEvalResult test = testExpressionIfNeeded(request, existing, expressionChanged);

        List<String> changes = diff(existing, request);
        apply(existing, request);
        existing.setVersionNo(bumpVersion(existing.getVersionNo()));
        existing.setUpdatedBy(operator);
        existing.setUpdateTime(LocalDateTime.now());
        applyTest(existing, test);
        ruleMapper.updateById(existing);
        saveSealItems(existing, request);
        saveOcrItems(existing, request);
        recordVersion(existing, changes.isEmpty()
                ? "本次保存未修改数据项"
                : "修改 " + changes.size() + " 项数据项：" + String.join("、", changes), operator);
        return existing;
    }

    @Transactional
    @Override
    public BizRule updateStatus(Long id, String status, String operator) {
        if (!RULE_STATUS.contains(status)) {
            throw new BizException("不支持的规则状态：" + status);
        }
        BizRule rule = get(id);
        if (BizRule.STATUS_EFFECTIVE.equals(status)
                && BizRule.TYPE_CODE.equals(rule.getRuleType())
                && !Integer.valueOf(1).equals(rule.getExprTested())) {
            throw new BizException("规则表达式尚未通过测试，不能启用");
        }
        String before = rule.getStatus();
        rule.setStatus(status);
        rule.setUpdatedBy(operator);
        rule.setUpdateTime(LocalDateTime.now());
        ruleMapper.updateById(rule);
        recordVersion(rule, "状态由「" + STATUS_NAME.getOrDefault(before, before)
                + "」变更为「" + STATUS_NAME.getOrDefault(status, status) + "」", operator);
        return rule;
    }

    @Transactional
    @Override
    public void delete(Long id, String operator) {
        BizRule rule = get(id);
        if (!BizRule.STATUS_DRAFT.equals(rule.getStatus())) {
            throw new BizException("仅草稿状态的规则可删除，已生效规则请先停用或归档");
        }
        sealItemMapper.delete(new LambdaQueryWrapper<BizRuleSealItem>().eq(BizRuleSealItem::getRuleId, id));
        ocrItemMapper.delete(new LambdaQueryWrapper<BizRuleOcrItem>().eq(BizRuleOcrItem::getRuleId, id));
        caseMapper.delete(new LambdaQueryWrapper<BizRuleCase>().eq(BizRuleCase::getRuleId, id));
        versionMapper.delete(new LambdaQueryWrapper<BizRuleVersion>().eq(BizRuleVersion::getRuleId, id));
        ruleMapper.deleteById(id);
    }

    @Transactional
    @Override
    public Map<String, Object> batchUpdateStatus(List<Long> ids, String status, String operator) {
        if (ids == null || ids.isEmpty()) {
            throw new BizException("请先勾选需要操作的规则");
        }
        if (!BizRule.STATUS_EFFECTIVE.equals(status) && !BizRule.STATUS_DISABLED.equals(status)) {
            throw new BizException("批量操作仅支持启用或停用");
        }
        int updated = 0;
        int skipped = 0;
        for (Long id : ids) {
            BizRule rule = ruleMapper.selectById(id);
            if (rule == null) {
                skipped++;
                continue;
            }
            if (BizRule.STATUS_EFFECTIVE.equals(status)) {
                if (BizRule.STATUS_EFFECTIVE.equals(rule.getStatus())) {
                    skipped++;
                    continue;
                }
                if (BizRule.TYPE_CODE.equals(rule.getRuleType())
                        && !Integer.valueOf(1).equals(rule.getExprTested())) {
                    skipped++;
                    continue;
                }
            } else if (!BizRule.STATUS_EFFECTIVE.equals(rule.getStatus())) {
                skipped++;
                continue;
            }
            updateStatus(id, status, operator);
            updated++;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("updated", updated);
        result.put("skipped", skipped);
        return result;
    }

    @Transactional
    @Override
    public Map<String, Object> batchDelete(List<Long> ids, String operator) {
        if (ids == null || ids.isEmpty()) {
            throw new BizException("请先勾选需要删除的规则");
        }
        int deleted = 0;
        int skipped = 0;
        for (Long id : ids) {
            BizRule rule = ruleMapper.selectById(id);
            if (rule == null || !BizRule.STATUS_DRAFT.equals(rule.getStatus())) {
                skipped++;
                continue;
            }
            delete(id, operator);
            deleted++;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("deleted", deleted);
        result.put("skipped", skipped);
        return result;
    }

    @Override
    public List<BizRuleVersion> history(Long id) {        get(id);
        return versionMapper.selectList(new LambdaQueryWrapper<BizRuleVersion>()
                .eq(BizRuleVersion::getRuleId, id)
                .orderByDesc(BizRuleVersion::getCreateTime)
                .orderByDesc(BizRuleVersion::getId));
    }

    @Override
    public RuleTestResultVO test(String expression, Map<String, Object> sampleData) {
        if (!hasText(expression)) {
            throw new BizException("判定表达式不能为空");
        }
        if (sampleData == null || sampleData.isEmpty()) {
            throw new BizException("请先维护样例数据再执行测试");
        }
        long start = System.currentTimeMillis();
        RuleEvalResult result;
        try {
            result = queueService.execute(ResourceQueueService.TYPE_RULE,
                    () -> expressionEngine.evaluate(expression, sampleData));
        } catch (ExpressionException e) {
            throw new BizException("表达式测试未通过：" + e.getMessage());
        }
        RuleTestResultVO vo = new RuleTestResultVO();
        vo.setPassed(result.isPassed());
        vo.setConclusion(result.getConclusion());
        vo.setMessage(result.getMessage());
        vo.setMissingVariables(result.getMissingVariables());
        vo.setDurationMs(System.currentTimeMillis() - start);
        return vo;
    }

    @Override
    public RuleTestResultVO testById(Long id, Map<String, Object> sampleData) {
        BizRule rule = get(id);
        if (!BizRule.TYPE_CODE.equals(rule.getRuleType())) {
            throw new BizException("仅代码逻辑规则支持表达式测试");
        }
        return test(rule.getExpression(), sampleData);
    }

    @Override
    public AiTestResultVO aiTest(Long id, String text) {
        BizRule rule = get(id);
        if (!BizRule.TYPE_AI.equals(rule.getRuleType())) {
            throw new BizException("仅 AI 智能体规则支持 AI 试跑");
        }
        if (!hasText(text)) {
            throw new BizException("请先填写待判定的材料文本");
        }
        if (!aiGateway.isConfigured()) {
            AiTestResultVO vo = localAiTest(rule, text);
            vo.setMessage(vo.getMessage() + "（未接入模型通道，按本地规则兜底）");
            return vo;
        }
        try {
            return modelAiTest(rule, text);
        } catch (AiModelException e) {
            AiTestResultVO vo = localAiTest(rule, text);
            vo.setMessage(vo.getMessage() + "（模型通道不可用，已降级至第 4 级纯规则兜底：" + e.getMessage() + "）");
            return vo;
        }
    }

    private AiTestResultVO modelAiTest(BizRule rule, String text) {
        String system = promptService.systemPrompt(AiPromptDefaults.SCENE_RULE, BizAiPrompt.VARIANT_DEFAULT);
        String user = promptService.userPrompt(AiPromptDefaults.SCENE_RULE, BizAiPrompt.VARIANT_DEFAULT,
                Map.of("code", blankToDash(rule.getCode()),
                        "name", blankToDash(rule.getName()),
                        "content", blankToDash(rule.getContent()),
                        "text", text));
        AiChatResult result = aiGateway.chat(AiChatScene.RULE, system, user, false);
        JsonNode node;
        try {
            node = objectMapper.readTree(stripFence(result.content()));
        } catch (JsonProcessingException e) {
            throw new AiModelException(AiModelException.BAD_RESPONSE, "模型输出不是合法 JSON", true, null);
        }
        String conclusion = node.path("conclusion").asText("INSUFFICIENT").trim().toUpperCase();
        if (!List.of(RuleEvalResult.PASS, RuleEvalResult.FAIL, RuleEvalResult.INSUFFICIENT).contains(conclusion)) {
            conclusion = RuleEvalResult.INSUFFICIENT;
        }
        String basis = node.path("basis").asText("").trim();
        if (basis.isEmpty()) {
            basis = "模型未给出判定依据";
        }
        BigDecimal confidence = BigDecimal.valueOf(Math.max(0, Math.min(1,
                node.path("confidence").asDouble(0.6)))).setScale(4, java.math.RoundingMode.HALF_UP);

        Map<String, Object> output = new LinkedHashMap<>();
        output.put("conclusion", conclusion);
        output.put("basis", basis);
        output.put("confidence", confidence);
        output.put("model", result.model());
        output.put("degraded", result.degraded());
        output.put("totalTokens", result.totalTokens());
        AiTestResultVO vo = new AiTestResultVO();
        vo.setConclusion(conclusion);
        vo.setBasis(basis);
        vo.setLocation("模型研判（" + result.model() + "）");
        vo.setConfidence(confidence);
        vo.setAttempts(Math.min(1 + result.degradedLevel(),
                Math.max(1, rule.getAiRetry() == null ? 1 : rule.getAiRetry())));
        vo.setOutputJson(writeJson(output));
        vo.setMessage("AI 试跑完成：判定" + conclusionName(conclusion)
                + "（模型 " + result.model() + (result.degraded() ? "，已降级 " + result.degradedLevel() + " 级" : "") + "）");
        return vo;
    }

    private String conclusionName(String conclusion) {
        return switch (conclusion) {
            case RuleEvalResult.PASS -> "通过";
            case RuleEvalResult.FAIL -> "不通过";
            default -> "依据不足，建议补正材料";
        };
    }

    private String stripFence(String content) {
        String text = content == null ? "" : content.trim();
        if (text.startsWith("```")) {
            int idx = text.indexOf('\n');
            text = idx > 0 ? text.substring(idx + 1) : text.substring(3);
            if (text.endsWith("```")) {
                text = text.substring(0, text.length() - 3);
            }
        }
        return text.trim();
    }

    private String blankToDash(String value) {
        return hasText(value) ? value : "—";
    }

    @Override
    public AiTestResultVO localAiTest(BizRule rule, String text) {
        String conclusion;
        String basis;
        BigDecimal confidence;
        if (text.contains("不一致") || text.contains("未加盖") || text.contains("缺失") || text.contains("错敏")) {
            conclusion = RuleEvalResult.FAIL;
            basis = "命中异常表述：" + excerpt(text);
            confidence = new BigDecimal("0.9300");
        } else if (text.contains("无法判断") || text.contains("未提供")) {
            conclusion = RuleEvalResult.INSUFFICIENT;
            basis = "材料未覆盖判定要点：" + excerpt(text);
            confidence = new BigDecimal("0.6100");
        } else {
            conclusion = RuleEvalResult.PASS;
            basis = "未命中异常表述：" + excerpt(text);
            confidence = new BigDecimal("0.9200");
        }
        int attempts = confidence.compareTo(new BigDecimal("0.7000")) < 0 ? 2 : 1;
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("conclusion", conclusion);
        output.put("basis", basis);
        output.put("differences", RuleEvalResult.PASS.equals(conclusion) ? List.of() : List.of(basis));
        AiTestResultVO vo = new AiTestResultVO();
        vo.setConclusion(conclusion);
        vo.setBasis(basis);
        vo.setLocation("材料原文第 1 段");
        vo.setConfidence(confidence);
        vo.setAttempts(Math.min(attempts, Math.max(1, rule.getAiRetry() == null ? 1 : rule.getAiRetry())));
        vo.setOutputJson(writeJson(output));
        vo.setMessage(RuleEvalResult.PASS.equals(conclusion) ? "AI 试跑完成：判定通过"
                : RuleEvalResult.FAIL.equals(conclusion) ? "AI 试跑完成：判定不通过"
                : "AI 试跑完成：依据不足，建议补正材料");
        return vo;
    }

    // ============================================================
    // 内部方法
    // ============================================================
    private RuleEvalResult testExpressionIfNeeded(RuleSaveRequest request, BizRule existing, boolean expressionChanged) {
        if (!BizRule.TYPE_CODE.equals(request.getRuleType())) {
            return null;
        }
        if (!hasText(request.getExpression())) {
            throw new BizException("代码逻辑规则必须配置判定表达式");
        }
        boolean needTest = existing == null || expressionChanged
                || !Integer.valueOf(1).equals(existing.getExprTested());
        if (!needTest) {
            return null;
        }
        if (request.getSampleData() == null || request.getSampleData().isEmpty()) {
            throw new BizException("保存前必须维护样例数据并执行测试");
        }
        RuleEvalResult result;
        try {
            result = queueService.execute(ResourceQueueService.TYPE_RULE,
                    () -> expressionEngine.evaluate(request.getExpression(), request.getSampleData()));
        } catch (ExpressionException e) {
            throw new BizException("表达式测试未通过：" + e.getMessage());
        }
        if (RuleEvalResult.INSUFFICIENT.equals(result.getConclusion())) {
            throw new BizException("表达式测试未通过：" + result.getMessage() + "，请补全样例数据后重新测试");
        }
        return result;
    }

    private void applyTest(BizRule rule, RuleEvalResult result) {
        if (result == null) {
            if (!BizRule.TYPE_CODE.equals(rule.getRuleType())) {
                rule.setExprTested(0);
                rule.setExprTestTime(null);
                rule.setExprTestResult(null);
            }
            return;
        }
        rule.setExprTested(1);
        rule.setExprTestTime(LocalDateTime.now());
        rule.setExprTestResult(result.getMessage());
    }

    private void validate(RuleSaveRequest request, Long excludeId) {
        if (!hasText(request.getCode())) {
            throw new BizException("规则唯一编号不能为空");
        }
        if (!hasText(request.getName())) {
            throw new BizException("规则名称不能为空");
        }
        if (!RULE_TYPES.contains(request.getRuleType())) {
            throw new BizException("请选择规则类型");
        }
        if (hasText(request.getAnalysisType()) && !ANALYSIS_ORDER.contains(request.getAnalysisType())) {
            throw new BizException("不支持的分析类型：" + request.getAnalysisType());
        }
        if (request.getCategoryId() != null) {
            getCategory(request.getCategoryId());
        }
        Long exists = ruleMapper.selectCount(new LambdaQueryWrapper<BizRule>()
                .eq(BizRule::getCode, request.getCode().trim())
                .ne(excludeId != null, BizRule::getId, excludeId));
        if (exists != null && exists > 0) {
            throw new BizException("规则唯一编号「" + request.getCode().trim() + "」已存在");
        }
    }

    private void apply(BizRule rule, RuleSaveRequest request) {
        rule.setCode(request.getCode().trim());
        rule.setName(request.getName().trim());
        rule.setAnalysisType(hasText(request.getAnalysisType())
                ? request.getAnalysisType() : BizRule.ANA_COMPLETENESS);
        rule.setCategoryId(request.getCategoryId());
        rule.setRuleType(request.getRuleType());
        rule.setL1(request.getL1());
        rule.setL2(request.getL2());
        rule.setContent(request.getContent());
        rule.setDescription(request.getDescription());
        rule.setProjectType(request.getProjectType());
        rule.setFundField(request.getFundField());
        rule.setBatchVer(request.getBatchVer());
        rule.setOwner(request.getOwner());
        rule.setIsKey(request.getIsKey() == null ? 0 : request.getIsKey());
        rule.setStatus(hasText(request.getStatus()) ? request.getStatus() : BizRule.STATUS_DRAFT);
        rule.setExpression(request.getExpression());
        if (BizRule.TYPE_AI.equals(request.getRuleType())) {
            rule.setAiSystemPrompt(request.getAiSystemPrompt());
            rule.setAiUserPrompt(request.getAiUserPrompt());
            rule.setAiRetry(request.getAiRetry() == null ? 1 : request.getAiRetry());
            rule.setAiMinConfidence(request.getAiMinConfidence() == null
                    ? new BigDecimal("0.7000") : request.getAiMinConfidence());
        }
        if (BizRule.TYPE_SEAL.equals(request.getRuleType())) {
            rule.setSealDocScope(request.getSealDocScope());
            rule.setSealMinConfidence(request.getSealMinConfidence() == null
                    ? new BigDecimal("0.8500") : request.getSealMinConfidence());
            rule.setSealTiltMax(request.getSealTiltMax() == null ? 15 : request.getSealTiltMax());
            rule.setSealCoverMax(request.getSealCoverMax() == null ? 20 : request.getSealCoverMax());
            rule.setSealOcr(request.getSealOcr() == null ? 1 : request.getSealOcr());
            rule.setSealPos(request.getSealPos() == null ? 1 : request.getSealPos());
            rule.setSealAbn(request.getSealAbn() == null ? 1 : request.getSealAbn());
            rule.setSealOrder(request.getSealOrder() == null ? 1 : request.getSealOrder());
        }
        rule.setRemark(request.getRemark());
    }

    private void saveSealItems(BizRule rule, RuleSaveRequest request) {
        sealItemMapper.delete(new LambdaQueryWrapper<BizRuleSealItem>()
                .eq(BizRuleSealItem::getRuleId, rule.getId()));
        if (!BizRule.TYPE_SEAL.equals(rule.getRuleType()) || request.getSealItems() == null) {
            return;
        }
        int index = 1;
        for (BizRuleSealItem item : request.getSealItems()) {
            if (item == null || !hasText(item.getDocName())) {
                continue;
            }
            item.setId(null);
            item.setRuleId(rule.getId());
            item.setSealOrder(item.getSealOrder() == null ? index : item.getSealOrder());
            item.setRequired(item.getRequired() == null ? 1 : item.getRequired());
            item.setConsistency(item.getConsistency() == null ? 1 : item.getConsistency());
            item.setSortNo(item.getSortNo() == null ? index : item.getSortNo());
            item.setCreateTime(LocalDateTime.now());
            sealItemMapper.insert(item);
            index++;
        }
    }

    private void saveOcrItems(BizRule rule, RuleSaveRequest request) {
        ocrItemMapper.delete(new LambdaQueryWrapper<BizRuleOcrItem>()
                .eq(BizRuleOcrItem::getRuleId, rule.getId()));
        if (!BizRule.TYPE_SEAL.equals(rule.getRuleType()) || request.getOcrItems() == null) {
            return;
        }
        int index = 1;
        for (BizRuleOcrItem item : request.getOcrItems()) {
            if (item == null || !hasText(item.getItemName())) {
                continue;
            }
            item.setId(null);
            item.setRuleId(rule.getId());
            item.setMinCount(item.getMinCount() == null ? 1 : item.getMinCount());
            item.setSortNo(item.getSortNo() == null ? index : item.getSortNo());
            item.setCreateTime(LocalDateTime.now());
            ocrItemMapper.insert(item);
            index++;
        }
    }

    private void recordVersion(BizRule rule, String note, String operator) {
        BizRuleVersion version = new BizRuleVersion();
        version.setRuleId(rule.getId());
        version.setRuleCode(rule.getCode());
        version.setVersionNo(rule.getVersionNo());
        version.setChangeNote(note);
        version.setSnapshotJson(writeJson(snapshot(rule)));
        version.setOperator(operator);
        version.setCreateTime(LocalDateTime.now());
        versionMapper.insert(version);
    }

    private Map<String, Object> snapshot(BizRule rule) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("规则名称", rule.getName());
        map.put("规则一级条目", rule.getL1());
        map.put("规则二级条目", rule.getL2());
        map.put("分析类型", rule.getAnalysisType());
        map.put("规则分类ID", rule.getCategoryId());
        map.put("规则类型", rule.getRuleType());
        map.put("评审内容", rule.getContent());
        map.put("判定表达式", rule.getExpression());
        map.put("关键项", Integer.valueOf(1).equals(rule.getIsKey()) ? "是" : "否");
        map.put("状态", rule.getStatus());
        map.put("版本", rule.getVersionNo());
        return map;
    }

    private List<String> diff(BizRule existing, RuleSaveRequest request) {
        List<String> changes = new ArrayList<>();
        appendChange(changes, "规则名称", existing.getName(), request.getName());
        appendChange(changes, "规则一级条目", existing.getL1(), request.getL1());
        appendChange(changes, "规则二级条目", existing.getL2(), request.getL2());
        appendChange(changes, "分析类型", existing.getAnalysisType(), request.getAnalysisType());
        if (!Objects.equals(existing.getCategoryId(), request.getCategoryId())) {
            changes.add("规则分类");
        }
        appendChange(changes, "规则类型", existing.getRuleType(), request.getRuleType());
        appendChange(changes, "评审内容", existing.getContent(), request.getContent());
        appendChange(changes, "判定表达式", existing.getExpression(), request.getExpression());
        appendChange(changes, "责任人", existing.getOwner(), request.getOwner());
        appendChange(changes, "状态", existing.getStatus(), request.getStatus());
        String beforeKey = Integer.valueOf(1).equals(existing.getIsKey()) ? "1" : "0";
        String afterKey = request.getIsKey() != null && request.getIsKey() == 1 ? "1" : "0";
        appendChange(changes, "关键项", beforeKey, afterKey);
        return changes;
    }

    private void appendChange(List<String> changes, String label, String before, String after) {
        if (after != null && !trimToEmpty(before).equals(trimToEmpty(after))) {
            changes.add(label);
        }
    }

    private int dataItemCount(BizRule rule) {
        int count = 6;
        if (BizRule.TYPE_CODE.equals(rule.getRuleType())) {
            count++;
        }
        if (BizRule.TYPE_AI.equals(rule.getRuleType())) {
            count += 2;
        }
        if (BizRule.TYPE_SEAL.equals(rule.getRuleType())) {
            count += 2;
        }
        return count;
    }

    private RuleTreeVO.RuleLiteVO toLite(BizRule rule) {
        RuleTreeVO.RuleLiteVO vo = new RuleTreeVO.RuleLiteVO();
        vo.setId(rule.getId());
        vo.setCode(rule.getCode());
        vo.setName(rule.getName());
        vo.setL1(rule.getL1());
        vo.setL2(rule.getL2());
        vo.setAnalysisType(rule.getAnalysisType());
        vo.setCategoryId(rule.getCategoryId());
        vo.setRuleType(rule.getRuleType());
        vo.setStatus(rule.getStatus());
        vo.setIsKey(rule.getIsKey());
        vo.setVersionNo(rule.getVersionNo());
        return vo;
    }

    private boolean matchKeyword(BizRule rule, String keyword) {
        return contains(rule.getName(), keyword) || contains(rule.getCode(), keyword)
                || contains(rule.getL2(), keyword) || contains(rule.getContent(), keyword);
    }

    private boolean contains(String source, String keyword) {
        return source != null && source.contains(keyword);
    }

    private int count(List<BizRule> rules, String status) {
        return (int) rules.stream().filter(rule -> status.equals(rule.getStatus())).count();
    }

    private String bumpVersion(String version) {
        if (version == null) {
            return "V1.1";
        }
        Matcher matcher = VERSION_PATTERN.matcher(version.trim());
        if (!matcher.matches()) {
            return "V1.1";
        }
        return "V" + matcher.group(1) + "." + (Integer.parseInt(matcher.group(2)) + 1);
    }

    private String excerpt(String text) {
        String clean = text.replaceAll("\\s+", " ").trim();
        return clean.length() > 40 ? clean.substring(0, 40) + "…" : clean;
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new BizException("规则快照生成失败：" + e.getOriginalMessage());
        }
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
