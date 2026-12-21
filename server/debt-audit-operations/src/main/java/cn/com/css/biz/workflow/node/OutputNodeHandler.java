package cn.com.css.biz.workflow.node;

import cn.com.css.biz.workflow.ProjectConclusion;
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
 * 回输节点：按节点配置组装结构化结论（回传债务模块）与审核报告请求标记。
 *
 * <p>报告文件由报告模块按请求生成，本节点只输出请求标记并标注 reportGenerated=false，
 * 未生成文件时不伪造报告地址。
 */
@Component
public class OutputNodeHandler implements WorkflowNodeHandler {

    private static final String REPORT_TYPE = "AUDIT_REPORT";

    @Override
    public Set<String> types() {
        return Set.of(WorkflowNodeTypes.OUTPUT);
    }

    @Override
    public String label() {
        return "结果输出";
    }

    @Override
    public String description() {
        return "组装结构化项目结论与审核报告请求标记，报告文件由报告模块按请求生成";
    }

    @Override
    public Set<String> produces() {
        return Set.of("conclusion");
    }

    @Override
    public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input, Map<String, Object> context) {
        Map<String, Object> output = NodeSupport.passthrough(input);
        boolean conclusionEnabled = NodeSupport.configBool(node, "outputConclusion", true);
        boolean reportEnabled = NodeSupport.configBool(node, "outputReport", true);
        String workflowName = context == null ? null : NodeSupport.text(context.get("workflowName"));

        Map<String, Object> conclusion = new LinkedHashMap<>();
        if (workflowName != null) {
            conclusion.put("workflowName", workflowName);
        }
        copyIfPresent(conclusion, input, "projectId");
        copyIfPresent(conclusion, input, "projectCode");
        copyIfPresent(conclusion, input, "projectName");
        copyIfPresent(conclusion, input, "riskLevel");
        copyIfPresent(conclusion, input, "vetoed");
        copyIfPresent(conclusion, input, "indicators");
        copyIfPresent(conclusion, input, "rules");
        copyIfPresent(conclusion, input, "indicatorCount");
        copyIfPresent(conclusion, input, "ruleCount");
        if (input.containsKey("degraded")) {
            conclusion.put("degraded", input.get("degraded"));
        }
        output.put("conclusionEnabled", conclusionEnabled);
        output.put("conclusion", conclusionEnabled ? conclusion : Map.of());
        List<Map<String, Object>> projects = projectConclusions(input);
        if (!projects.isEmpty()) {
            output.put("projects", projects);
        }
        output.put("reportEnabled", reportEnabled);
        output.put("reportGenerated", false);
        if (reportEnabled) {
            Map<String, Object> request = new LinkedHashMap<>();
            if (workflowName != null) {
                request.put("workflowName", workflowName);
            }
            copyIfPresent(request, input, "projectId");
            copyIfPresent(request, input, "projectName");
            request.put("reportType", REPORT_TYPE);
            request.put("status", "PENDING");
            output.put("reportRequest", request);
            output.put("message", "已输出结构化结论与报告请求标记，报告文件需在报告模块按请求生成");
        } else {
            output.put("message", "已关闭审核报告输出，仅回传结构化结论");
        }
        Object fields = node.getConfig() == null ? null : node.getConfig().get("outputs");
        if (fields instanceof List<?> list && !list.isEmpty()) {
            output.put("fields", list);
        }
        return output;
    }

    private void copyIfPresent(Map<String, Object> target, Map<String, Object> source, String key) {
        Object value = source.get(key);
        if (value == null || NodeSupport.text(value) == null) {
            return;
        }
        target.put(key, value);
    }

    /**
     * 项目结论输出：任务按项目逐个触发运行时，输出固定契约
     * {@code projects:[{projectId, projectCode, projectName, status, riskLevel, riskBasis}]}，
     * 供任务执行回写与上游系统按项目取结论；上游已给出 projects 数组时原样透传，不重复加工。
     * 没有 projectId 时不输出该字段，避免拼出一条无归属的结论。
     */
    private List<Map<String, Object>> projectConclusions(Map<String, Object> input) {
        Object provided = input.get("projects");
        if (provided instanceof List<?> list && !list.isEmpty()) {
            List<Map<String, Object>> passed = new ArrayList<>();
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    passed.add(cast(map));
                }
            }
            return passed;
        }
        Long projectId = NodeSupport.longValue(input.get("projectId"));
        if (projectId == null) {
            return List.of();
        }
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("projectId", projectId);
        copyIfPresent(item, input, "projectCode");
        copyIfPresent(item, input, "projectName");
        String status = ProjectConclusion.normalize(input.get("projectStatus"));
        if (status == null) {
            status = ProjectConclusion.ofRisk(input.get("riskLevel"));
        }
        if (status != null) {
            item.put("status", status);
        }
        copyIfPresent(item, input, "riskLevel");
        copyIfPresent(item, input, "riskBasis");
        copyIfPresent(item, input, "vetoed");
        return List.of(item);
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
