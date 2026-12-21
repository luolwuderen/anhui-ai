package cn.com.css.biz.workflow.node;

import cn.com.css.biz.dto.RuleEvalResult;
import cn.com.css.biz.entity.BizRule;
import cn.com.css.biz.mapper.BizRuleMapper;
import cn.com.css.biz.rule.ExpressionException;
import cn.com.css.biz.rule.RuleExpressionEngine;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.engine.WorkflowNodeHandler;
import cn.com.css.common.exception.BizException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 规则判定节点：按规则集配置（规则编码或规则 ID，逗号分隔）加载规则，
 * 用入参与指标提取结果装配变量后逐条走 {@link RuleExpressionEngine} 求值。
 *
 * <p>结论口径：PASS 通过 / FAIL 不通过 / INSUFFICIENT 依据不足 / SKIPPED 未参与 / ERROR 表达式异常；
 * 配置 veto 时任一规则不通过即一票否决。未执行的规则逐条给出原因，不按通过计入。
 */
@Component
public class RuleNodeHandler implements WorkflowNodeHandler {

    public static final String CONCLUSION_VETO = "VETO";
    public static final String CONCLUSION_PASS = "PASS";
    public static final String CONCLUSION_FAIL = "FAIL";
    public static final String CONCLUSION_INSUFFICIENT = "INSUFFICIENT";
    public static final String CONCLUSION_SKIPPED = "SKIPPED";
    public static final String CONCLUSION_ERROR = "ERROR";

    private static final Pattern EVIDENCE_VARIABLE_PATTERN =
            Pattern.compile("(MAT|CMP|BUD|COST|REV)([0-9]*)_[A-Z0-9_]+@(SFA|CPB|LGL|APR|UNIT|BUD|REV)");

    private final RuleExpressionEngine expressionEngine;
    private final BizRuleMapper ruleMapper;
    private final RuleVariableAssembler variableAssembler;

    public RuleNodeHandler(RuleExpressionEngine expressionEngine,
                           BizRuleMapper ruleMapper,
                           RuleVariableAssembler variableAssembler) {
        this.expressionEngine = expressionEngine;
        this.ruleMapper = ruleMapper;
        this.variableAssembler = variableAssembler;
    }

    @Override
    public Set<String> types() {
        return Set.of(WorkflowNodeTypes.RULE);
    }

    @Override
    public String label() {
        return "规则判断";
    }

    @Override
    public String description() {
        return "执行绑定规则集或全部生效规则，输出通过、不通过、依据不足条数与一票否决结论";
    }

    @Override
    public Set<String> produces() {
        return Set.of("rules");
    }

    @Override
    public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input, Map<String, Object> context) {
        Map<String, Object> output = NodeSupport.passthrough(input);
        String ruleSet = NodeSupport.config(node, "ruleSet");
        if (ruleSet == null) {
            output.put("rules", List.of());
            output.put("ruleCount", 0);
            output.put("passedCount", 0);
            output.put("failedCount", 0);
            output.put("insufficientCount", 0);
            output.put("vetoed", false);
            output.put("conclusion", CONCLUSION_SKIPPED);
            output.put("degraded", true);
            output.put("message", "规则节点未绑定规则集（ruleSet），未执行规则判定");
            return output;
        }
        List<BizRule> rules = resolve(ruleSet);
        if (rules.isEmpty()) {
            throw new BizException("规则集不存在：" + ruleSet);
        }
        boolean veto = NodeSupport.configBool(node, "veto", false);
        Map<String, Object> variables = variableAssembler.assemble(input);
        List<Map<String, Object>> items = new ArrayList<>(rules.size());
        int passed = 0;
        int failed = 0;
        int insufficient = 0;
        int skipped = 0;
        int errors = 0;
        boolean vetoed = false;
        for (BizRule rule : rules) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("ruleId", rule.getId());
            item.put("code", rule.getCode());
            item.put("name", rule.getName());
            putIfPresent(item, "ruleType", rule.getRuleType());
            String expression = NodeSupport.text(rule.getExpression());
            if (!BizRule.STATUS_EFFECTIVE.equals(rule.getStatus())) {
                item.put("conclusion", CONCLUSION_SKIPPED);
                item.put("message", "规则状态为 " + rule.getStatus() + "，未参与判定");
                skipped++;
                items.add(item);
                continue;
            }
            if (expression == null) {
                item.put("conclusion", CONCLUSION_SKIPPED);
                item.put("message", "规则未配置判定表达式，需在规则库补充后执行");
                skipped++;
                items.add(item);
                continue;
            }
            try {
                RuleEvalResult result = expressionEngine.evaluate(expression, variables);
                item.put("conclusion", result.getConclusion());
                item.put("passed", result.isPassed());
                putIfPresent(item, "message", result.getMessage());
                if (!result.getMissingVariables().isEmpty()) {
                    item.put("missingVariables", result.getMissingVariables());
                }
                enrichMaterialEvidence(item, expression, variables);
                if (RuleEvalResult.PASS.equals(result.getConclusion())) {
                    passed++;
                } else if (RuleEvalResult.FAIL.equals(result.getConclusion())) {
                    failed++;
                    vetoed = vetoed || veto;
                } else {
                    insufficient++;
                }
            } catch (ExpressionException e) {
                item.put("conclusion", CONCLUSION_ERROR);
                item.put("message", "表达式求值失败：" + e.getMessage());
                errors++;
            }
            items.add(item);
        }
        output.put("rules", items);
        output.put("ruleCount", rules.size());
        output.put("passedCount", passed);
        output.put("failedCount", failed);
        output.put("insufficientCount", insufficient);
        output.put("skippedCount", skipped);
        output.put("errorCount", errors);
        output.put("vetoed", vetoed);
        output.put("conclusion", vetoed ? CONCLUSION_VETO
                : failed > 0 ? CONCLUSION_FAIL
                : insufficient > 0 ? CONCLUSION_INSUFFICIENT
                : passed > 0 ? CONCLUSION_PASS : CONCLUSION_SKIPPED);
        output.put("degraded", errors > 0 || passed + failed + insufficient == 0);
        output.put("message", "规则判定完成：共 " + rules.size() + " 条，通过 " + passed + "，不通过 " + failed
                + "，依据不足 " + insufficient + "，未参与 " + skipped + "，异常 " + errors
                + (vetoed ? "；已触发一票否决" : ""));
        return output;
    }

    /** 将证据解析器产出的明细和定位信息补充到对应规则结果，便于审核项与报告回溯。 */
    private void enrichMaterialEvidence(Map<String, Object> item, String expression,
                                        Map<String, Object> variables) {
        if (expression == null || variables == null || variables.isEmpty()) {
            return;
        }
        Matcher matcher = EVIDENCE_VARIABLE_PATTERN.matcher(expression);
        List<String> details = new ArrayList<>();
        Set<String> processedKeys = new HashSet<>();
        String locationFile = null;
        String locationField = null;
        while (matcher.find()) {
            String family = matcher.group(1);
            String index = matcher.group(2);
            String suffix = matcher.group(3);
            String token = matcher.group();
            String name = token.substring(0, token.indexOf('@'));
            String[] parts = name.split("_");
            String subject = parts.length >= 2 ? parts[1] : "";

            List<String> candidates = new ArrayList<>();
            if ("REV".equals(family) && index != null && !index.isBlank()) {
                candidates.add("REV_DETAIL_" + index + "@" + suffix);
            } else if (!subject.isBlank()) {
                candidates.add(family + "_DETAIL_" + subject + "@" + suffix);
            }
            candidates.add(family + "_DETAIL@" + suffix);
            for (String key : candidates) {
                if (!processedKeys.add(key)) {
                    continue;
                }
                String detail = NodeSupport.text(variables.get(key));
                if (detail != null) {
                    details.add(detail);
                }
            }
            if (locationFile == null && "MAT".equals(family)) {
                locationFile = NodeSupport.text(variables.get("MAT_LOCATION_FILE@" + suffix));
                locationField = NodeSupport.text(variables.get("MAT_PAGE_HINT@" + suffix));
            }
        }
        if (locationFile != null) {
            item.put("locationFile", locationFile);
        }
        if (locationField != null) {
            item.put("locationField", locationField);
        }
        if (!details.isEmpty()) {
            String base = NodeSupport.text(item.get("message"));
            String evidence = String.join(" | ", details.stream().distinct().toList());
            item.put("message", base == null ? evidence : base + "；核验明细：" + evidence);
        }
    }

    /** 规则集解析：数字按规则 ID 查，其余按规则编码查。 */
    private List<BizRule> resolve(String ruleSet) {
        List<Long> ids = new ArrayList<>();
        List<String> codes = new ArrayList<>();
        for (String token : NodeSupport.tokens(ruleSet)) {
            Long id = NodeSupport.longValue(token);
            if (id == null) {
                codes.add(token);
            } else {
                ids.add(id);
            }
        }
        List<BizRule> rules = new ArrayList<>();
        if (!ids.isEmpty()) {
            rules.addAll(ruleMapper.selectBatchIds(ids));
        }
        if (!codes.isEmpty()) {
            rules.addAll(ruleMapper.selectList(new LambdaQueryWrapper<BizRule>()
                    .in(BizRule::getCode, codes)));
        }
        return rules;
    }

    private void putIfPresent(Map<String, Object> target, String key, Object value) {
        String text = NodeSupport.text(value);
        if (text != null) {
            target.put(key, value);
        }
    }
}
