package cn.com.css.biz.workflow.node;

import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.engine.WorkflowNodeHandler;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 结果聚合节点：汇总各并行分支结论，按「一票否决 → 规则不通过 → 依据不足/降级 → 通过」的固定口径判定风险等级。
 *
 * <p>汇总为确定性逻辑，不调用模型；每个分支只回传实际存在的结论字段，缺少结论的分支标注为未给出结论。
 */
@Component
public class AggNodeHandler implements WorkflowNodeHandler {

    public static final String RISK_HIGH = "HIGH";
    public static final String RISK_MEDIUM = "MEDIUM";
    public static final String RISK_LOW = "LOW";
    public static final String RISK_UNKNOWN = "UNKNOWN";

    @Override
    public Set<String> types() {
        return Set.of(WorkflowNodeTypes.AGG);
    }

    @Override
    public String label() {
        return "结果聚合";
    }

    @Override
    public String description() {
        return "按一票否决、规则不通过、依据不足、通过的固定口径汇总分支结论并判定风险等级";
    }

    @Override
    public Set<String> consumes() {
        return Set.of("branches");
    }

    @Override
    public Set<String> produces() {
        return Set.of("riskLevel", "conclusion");
    }

    @Override
    public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input, Map<String, Object> context) {
        Map<String, Object> output = NodeSupport.passthrough(input);
        List<Map<String, Object>> branches = branches(input.get("branches"));
        List<Map<String, Object>> summaries = new ArrayList<>(branches.size());
        boolean vetoed = false;
        int failed = 0;
        int passed = 0;
        int insufficient = 0;
        int missingIndicators = 0;
        int degradedBranches = 0;
        int conclusive = 0;
        boolean extractBranchSeen = false;
        for (Map<String, Object> branch : branches) {
            Map<String, Object> data = branch.get("output") instanceof Map<?, ?> raw ? cast(raw) : Map.of();
            String branchType = NodeSupport.text(data.get("nodeType"));
            Map<String, Object> summary = new LinkedHashMap<>();
            summary.put("from", branch.get("from"));
            if (branchType != null) {
                summary.put("nodeType", branchType);
            }
            boolean branchVetoed = Boolean.TRUE.equals(data.get("vetoed"));
            String conclusion = NodeSupport.text(data.get("conclusion"));
            summary.put("vetoed", branchVetoed);
            if (conclusion != null) {
                summary.put("conclusion", conclusion);
            }
            // 计数只取本分支自身产出的口径：规则分支看规则通过数，指标分支看指标缺口，避免上游透传值被重复累加
            int branchFailed = 0;
            int branchPassed = 0;
            int branchMissing = 0;
            int branchInsufficient = 0;
            if (WorkflowNodeTypes.RULE.equals(branchType)) {
                branchFailed = NodeSupport.intValue(data.get("failedCount"), 0);
                branchPassed = NodeSupport.intValue(data.get("passedCount"), 0);
                branchInsufficient = NodeSupport.intValue(data.get("insufficientCount"), 0);
            } else if (WorkflowNodeTypes.EXTRACT.equals(branchType)) {
                extractBranchSeen = true;
                branchMissing = NodeSupport.intValue(data.get("missingCount"), 0);
            }
            if (branchFailed > 0) {
                summary.put("failedCount", branchFailed);
            }
            if (branchPassed > 0) {
                summary.put("passedCount", branchPassed);
            }
            if (branchMissing > 0) {
                summary.put("missingCount", branchMissing);
            }
            if (branchInsufficient > 0) {
                summary.put("insufficientCount", branchInsufficient);
            }
            boolean branchDegraded = Boolean.TRUE.equals(data.get("degraded"));
            if (branchDegraded) {
                summary.put("degraded", true);
            }
            String message = NodeSupport.text(data.get("message"));
            if (message != null) {
                summary.put("message", message);
            }
            if (conclusion == null && !data.containsKey("rules") && !data.containsKey("indicators")) {
                summary.put("message", "该分支未给出可汇总的结论");
            } else {
                conclusive++;
            }
            summaries.add(summary);
            vetoed = vetoed || branchVetoed;
            failed += branchFailed;
            passed += branchPassed;
            insufficient += branchInsufficient;
            missingIndicators += branchMissing;
            if (branchDegraded) {
                degradedBranches++;
            }
        }

        // 无提取直连分支时，指标缺口只能取上游透传的合并入参；有提取分支仍按分支计数，避免上游值被重复累加
        boolean extractGapProvided = input.get("missingCount") != null;
        if (!extractBranchSeen && extractGapProvided) {
            missingIndicators = Math.max(0, NodeSupport.intValue(input.get("missingCount"), 0));
        }
        boolean indicatorGapKnown = extractBranchSeen || extractGapProvided;

        String riskLevel;
        String riskBasis;
        if (vetoed) {
            riskLevel = RISK_HIGH;
            riskBasis = "存在规则一票否决";
        } else if (failed > 0) {
            riskLevel = RISK_HIGH;
            riskBasis = "规则判定不通过 " + failed + " 条";
        } else if (missingIndicators > 0 || insufficient > 0) {
            riskLevel = RISK_MEDIUM;
            StringBuilder basis = new StringBuilder();
            if (missingIndicators > 0) {
                basis.append(extractBranchSeen ? "指标缺失 " : "上游指标缺失 ")
                        .append(missingIndicators).append(" 项");
            }
            if (insufficient > 0) {
                if (basis.length() > 0) {
                    basis.append("，");
                }
                basis.append("依据不足 ").append(insufficient).append(" 条");
            }
            riskBasis = basis.toString();
        } else if (degradedBranches > 0) {
            riskLevel = RISK_MEDIUM;
            riskBasis = degradedBranches + " 个分支处于降级执行，结论需人工复核";
        } else if (passed > 0) {
            riskLevel = RISK_LOW;
            riskBasis = indicatorGapKnown
                    ? "规则全部通过（" + passed + " 条），且未出现指标缺失"
                    : "规则全部通过（" + passed + " 条），未统计指标缺口（无提取分支且上游未提供 missingCount）";
        } else {
            riskLevel = RISK_UNKNOWN;
            riskBasis = "各分支均未给出可判定结论";
        }

        output.put("branches", summaries);
        output.put("branchCount", summaries.size());
        output.put("conclusiveBranches", conclusive);
        output.put("vetoed", vetoed);
        output.put("riskLevel", riskLevel);
        output.put("riskBasis", riskBasis);
        output.put("degraded", conclusive == 0 || degradedBranches > 0);
        output.put("conclusion", riskLevel);
        output.put("message", "聚合 " + summaries.size() + " 个分支，风险等级 " + riskLevel + "：" + riskBasis);
        return output;
    }

    private List<Map<String, Object>> branches(Object raw) {
        List<Map<String, Object>> branches = new ArrayList<>();
        if (!(raw instanceof List<?> list)) {
            return branches;
        }
        for (Object element : list) {
            if (element instanceof Map<?, ?> map) {
                branches.add(cast(map));
            }
        }
        return branches;
    }

    private Map<String, Object> cast(Map<?, ?> source) {
        Map<String, Object> map = new LinkedHashMap<>();
        source.forEach((key, value) -> {
            if (key != null) {
                map.put(String.valueOf(key), value);
            }
        });
        return map;
    }
}
