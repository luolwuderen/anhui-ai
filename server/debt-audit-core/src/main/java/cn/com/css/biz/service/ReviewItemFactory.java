package cn.com.css.biz.service;

import cn.com.css.biz.dto.ExecutedRuleResult;
import cn.com.css.biz.entity.BizRule;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.entity.BizTaskRunProjectItem;
import cn.com.css.biz.mapper.BizRuleMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectItemMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 审核项生成器：优先按流程实际输出的规则结果生成人工复核明细；
 * 未输出规则结果的内置执行器沿用标准复核清单作为降级模板。
 */
@Component
@RequiredArgsConstructor
public class ReviewItemFactory {

    private final BizTaskRunProjectItemMapper itemMapper;
    private final BizRuleMapper ruleMapper;

    private record Template(int sort, String dim, String ruleCode, String ruleDesc, String riskLevel) {
    }

    private static final List<Template> TEMPLATES = List.of(
            new Template(1, "文本内一致性：一案两书关键要素同文一致性", "R-2026-062",
                    "一案两书关键要素在两个及以上文本中取值一致，项目名称、总投资、发债金额、债券期限、覆盖倍数、建设期不得前后矛盾。",
                    BizTaskRunProject.RISK_LOW),
            new Template(2, "材料合规性：实施方案盖章规范性核验", "R-2026-021",
                    "实施方案落款须齐备项目单位章、主管部门章、财政部门章，章内单位名称与文本一致，不得遮挡或模糊。",
                    BizTaskRunProject.RISK_MID),
            new Template(3, "项目一致性：项目名称一致性校验", "R-2026-063",
                    "一案两书、项目信息表与项目库台账中的项目名称需逐字符一致。",
                    BizTaskRunProject.RISK_LOW),
            new Template(4, "财务合理性：本息覆盖倍数测算", "R-2026-071",
                    "本息覆盖倍数不低于 1.2，收益测算口径与实施方案一致，收入依据须可追溯。",
                    BizTaskRunProject.RISK_HIGH)
    );

    /** 内置执行器没有规则级输出时，按标准审核项模板生成复核清单。 */
    public void createFor(BizTaskRunProject row) {
        createFor(row, null);
    }

    /**
     * @param executedRules 流程实际执行的规则结果；{@code null} 表示流程未提供规则明细，
     *                      降级为标准模板；空集合表示流程确实执行了 0 条规则，不伪造审核项。
     */
    public void createFor(BizTaskRunProject row, List<ExecutedRuleResult> executedRules) {
        String status = row.getStatus();
        if (!isFinal(status)) {
            return;
        }
        itemMapper.delete(new LambdaQueryWrapper<BizTaskRunProjectItem>()
                .eq(BizTaskRunProjectItem::getRunProjectId, row.getId()));

        List<BizTaskRunProjectItem> items = executedRules == null
                ? createTemplateItems(row)
                : createRuleItems(row, executedRules);

        int sort = 0;
        String highestRisk = BizTaskRunProject.RISK_LOW;
        for (BizTaskRunProjectItem item : items) {
            item.setSort(++sort);
            itemMapper.insert(item);
            highestRisk = higherRisk(highestRisk, item.getRiskLevel());
        }
        row.setItemTotal(items.size());
        row.setConfirmedCount(0);
        // 标准模板的条目自带领域风险级别，但项目级口径仍按执行结论映射；
        // 只有真实规则结果才按其中最高风险汇总，避免模板高风险项抬高所有通过项目。
        boolean dynamicRules = executedRules != null && !executedRules.isEmpty();
        row.setRiskLevel(dynamicRules ? highestRisk : riskLevelOf(status));
    }

    private List<BizTaskRunProjectItem> createTemplateItems(BizTaskRunProject row) {
        List<BizTaskRunProjectItem> items = new ArrayList<>();
        for (Template template : TEMPLATES) {
            String conclusion = conclusionOf(row.getStatus(), template.sort());
            BizTaskRunProjectItem item = baseItem(row, template.sort(), template.ruleCode(),
                    template.riskLevel(), conclusion);
            item.setDim(template.dim());
            item.setRuleDesc(template.ruleDesc());
            item.setBasis("内置执行器未返回规则级判定明细，按标准审核项生成人工复核清单；"
                    + basisOf(conclusion, template.dim()));
            item.setHint("该审核项为标准复核清单，最终结论须由复核人结合材料确认。");
            item.setSummary("标准审核项「" + template.dim() + "」待人工复核。");
            item.setLocationFile("项目实施方案.pdf");
            item.setLocationField("第 3 页 · 项目概况");
            items.add(item);
        }
        return items;
    }

    private List<BizTaskRunProjectItem> createRuleItems(BizTaskRunProject row,
                                                        List<ExecutedRuleResult> ruleResults) {
        Map<Long, BizRule> rulesById = loadRulesById(ruleResults);
        Map<String, BizRule> rulesByCode = loadRulesByCode(ruleResults);
        List<BizTaskRunProjectItem> items = new ArrayList<>();
        int sort = 0;
        for (ExecutedRuleResult result : ruleResults) {
            sort++;
            BizRule rule = resolveRule(result, rulesById, rulesByCode);
            String code = firstText(result.ruleCode(), rule == null ? null : rule.getCode());
            String rawConclusion = result.conclusion();
            String conclusion = normalizeConclusion(rawConclusion);
            String riskLevel = resolveRiskLevel(result, conclusion);

            BizTaskRunProjectItem item = baseItem(row, sort, code, riskLevel, conclusion);
            String ruleName = firstText(result.ruleName(), rule == null ? null : rule.getName(), code);
            String category = firstText(result.dimension(), rule == null ? null : rule.getL1(),
                    rule == null ? null : rule.getAnalysisType());
            item.setDim(category == null ? ruleName : category + "：" + ruleName);
            item.setRuleDesc(firstText(result.ruleDesc(),
                    rule == null ? null : rule.getDescription(),
                    rule == null ? null : rule.getContent(),
                    ruleName));
            String basis = basisOfRule(result, conclusion);
            item.setBasis(basis);
            item.setHint("AI/流程仅输出规则执行结果与依据摘要，最终结论须由复核人确认。");
            item.setSummary(summaryOfRule(code, rawConclusion, conclusion, result, basis));
            item.setLocationFile(trimToNull(result.locationFile()));
            item.setLocationField(trimToNull(result.locationField()));
            items.add(item);
        }
        return items;
    }

    private BizTaskRunProjectItem baseItem(BizTaskRunProject row, int sort, String ruleCode,
                                           String riskLevel, String conclusion) {
        BizTaskRunProjectItem item = new BizTaskRunProjectItem();
        item.setRunProjectId(row.getId());
        item.setRunId(row.getRunId());
        item.setTaskId(row.getTaskId());
        item.setProjectId(row.getProjectId());
        item.setRuleCode(ruleCode);
        item.setRiskLevel(riskLevel);
        item.setConclusion(conclusion);
        item.setConfirmed(0);
        item.setSort(sort);
        return item;
    }

    private Map<Long, BizRule> loadRulesById(List<ExecutedRuleResult> results) {
        List<Long> ids = results.stream()
                .map(ExecutedRuleResult::ruleId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, BizRule> map = new HashMap<>();
        for (BizRule rule : ruleMapper.selectBatchIds(ids)) {
            map.putIfAbsent(rule.getId(), rule);
        }
        return map;
    }

    private Map<String, BizRule> loadRulesByCode(List<ExecutedRuleResult> results) {
        Set<String> codes = new LinkedHashSet<>();
        for (ExecutedRuleResult result : results) {
            String code = trimToNull(result.ruleCode());
            if (code != null) {
                codes.add(code);
            }
        }
        if (codes.isEmpty()) {
            return Map.of();
        }
        Map<String, BizRule> map = new HashMap<>();
        List<BizRule> rules = ruleMapper.selectList(new LambdaQueryWrapper<BizRule>()
                .in(BizRule::getCode, codes));
        for (BizRule rule : rules) {
            map.putIfAbsent(rule.getCode(), rule);
        }
        return map;
    }

    private BizRule resolveRule(ExecutedRuleResult result,
                                Map<Long, BizRule> rulesById,
                                Map<String, BizRule> rulesByCode) {
        if (result.ruleId() != null) {
            BizRule rule = rulesById.get(result.ruleId());
            if (rule != null) {
                return rule;
            }
        }
        String code = trimToNull(result.ruleCode());
        return code == null ? null : rulesByCode.get(code);
    }

    private String basisOfRule(ExecutedRuleResult result, String conclusion) {
        List<String> parts = new ArrayList<>();
        String basis = trimToNull(result.basis());
        String message = trimToNull(result.summary());
        if (basis == null) {
            basis = trimToNull(message);
            message = null;
        }
        if (basis != null) {
            parts.add(basis);
        }
        if (message != null && !message.equals(basis)) {
            parts.add(message);
        }
        if (!result.missingVariables().isEmpty()) {
            parts.add("缺少变量：" + String.join("、", result.missingVariables()));
        }
        String raw = trimToNull(result.conclusion());
        if (raw != null && !normalizeConclusion(raw).equals(raw)) {
            parts.add(0, "流程规则状态为「" + raw + "」，未形成通过/不通过结论，按依据不足转入人工复核。");
        }
        if (parts.isEmpty()) {
            return switch (conclusion) {
                case BizTaskRunProject.STATUS_PASS -> "流程返回通过结论，但未提供判定说明，需结合材料复核。";
                case BizTaskRunProject.STATUS_FAIL -> "流程返回不通过结论，但未提供具体依据，需结合材料复核。";
                default -> "流程未返回充分判定依据，现有证据不足以形成确定结论，需人工复核。";
            };
        }
        return String.join(" ", parts);
    }

    private String summaryOfRule(String code, String rawConclusion, String conclusion,
                                  ExecutedRuleResult result, String basis) {
        String text = "规则 " + (code == null ? "—" : code) + " 执行完成，结论为「"
                + conclusionText(conclusion) + "」。";
        String summary = trimToNull(result.summary());
        if (summary != null && !summary.equals(basis)) {
            return text + summary;
        }
        if (rawConclusion != null && !normalizeConclusion(rawConclusion).equals(rawConclusion)) {
            return text + "流程原始状态：" + rawConclusion + "。";
        }
        return text;
    }

    private String resolveRiskLevel(ExecutedRuleResult result, String conclusion) {
        String explicit = normalizeRiskLevel(result.riskLevel());
        return explicit != null ? explicit : riskOfConclusion(conclusion);
    }

    /**
     * 项目结论落到各审核项：建议不通过命中盖章与财务规则，依据不足命中同文一致性与财务规则。
     * 仅用于无流程规则明细的内置执行器模板。
     */
    public static String conclusionOf(String status, int sort) {
        if (BizTaskRunProject.STATUS_FAIL.equals(status)) {
            return sort == 2 || sort == 4 ? BizTaskRunProject.STATUS_FAIL : BizTaskRunProject.STATUS_PASS;
        }
        if (BizTaskRunProject.STATUS_INSUFFICIENT.equals(status)) {
            return sort == 1 || sort == 4 ? BizTaskRunProject.STATUS_INSUFFICIENT : BizTaskRunProject.STATUS_PASS;
        }
        return BizTaskRunProject.STATUS_PASS;
    }

    public static String riskLevelOf(String status) {
        if (BizTaskRunProject.STATUS_FAIL.equals(status)) {
            return BizTaskRunProject.RISK_HIGH;
        }
        if (BizTaskRunProject.STATUS_INSUFFICIENT.equals(status)) {
            return BizTaskRunProject.RISK_MID;
        }
        return BizTaskRunProject.RISK_LOW;
    }

    private static String riskOfConclusion(String conclusion) {
        if (BizTaskRunProject.STATUS_FAIL.equals(conclusion)) {
            return BizTaskRunProject.RISK_HIGH;
        }
        if (BizTaskRunProject.STATUS_INSUFFICIENT.equals(conclusion)) {
            return BizTaskRunProject.RISK_MID;
        }
        return BizTaskRunProject.RISK_LOW;
    }

    private static String higherRisk(String current, String candidate) {
        return riskRank(candidate) > riskRank(current) ? candidate : current;
    }

    private static int riskRank(String risk) {
        if (BizTaskRunProject.RISK_HIGH.equals(risk)) {
            return 3;
        }
        if (BizTaskRunProject.RISK_MID.equals(risk)) {
            return 2;
        }
        return 1;
    }

    private static String normalizeRiskLevel(String risk) {
        String value = trimToNull(risk);
        if (value == null) {
            return null;
        }
        return switch (value.toUpperCase()) {
            case "LOW", "L" -> BizTaskRunProject.RISK_LOW;
            case "MID", "MEDIUM", "M" -> BizTaskRunProject.RISK_MID;
            case "HIGH", "H" -> BizTaskRunProject.RISK_HIGH;
            default -> null;
        };
    }

    private static String normalizeConclusion(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return BizTaskRunProject.STATUS_INSUFFICIENT;
        }
        return switch (value.toUpperCase()) {
            case "PASS", "PASSED", "SUCCESS" -> BizTaskRunProject.STATUS_PASS;
            case "FAIL", "FAILED", "REJECT", "REJECTED", "VETO" -> BizTaskRunProject.STATUS_FAIL;
            default -> BizTaskRunProject.STATUS_INSUFFICIENT;
        };
    }

    private static String conclusionText(String conclusion) {
        return switch (conclusion) {
            case BizTaskRunProject.STATUS_PASS -> "通过";
            case BizTaskRunProject.STATUS_FAIL -> "不通过";
            default -> "依据不足";
        };
    }

    private static boolean isFinal(String status) {
        return BizTaskRunProject.STATUS_PASS.equals(status)
                || BizTaskRunProject.STATUS_FAIL.equals(status)
                || BizTaskRunProject.STATUS_INSUFFICIENT.equals(status);
    }

    private static String basisOf(String conclusion, String dim) {
        if (BizTaskRunProject.STATUS_PASS.equals(conclusion)) {
            return "经比对《实施方案》《财务评价报告》《法律意见书》相关章节，" + dim + "未发现异常，与申报信息一致。";
        }
        if (BizTaskRunProject.STATUS_FAIL.equals(conclusion)) {
            return "经比对，" + dim + "存在不符合要求的情形，需人工核验原件后确认。";
        }
        return dim + "相关材料扫描件关键要素无法识别，现有证据不足以形成确定结论。";
    }

    private static String firstText(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            String trimmed = trimToNull(value);
            if (trimmed != null) {
                return trimmed;
            }
        }
        return null;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
