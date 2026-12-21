package cn.com.css.biz.workflow;

import cn.com.css.biz.dto.WorkflowStepValidationVO;
import cn.com.css.biz.workflow.dsl.WorkflowNodePolicies;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.dsl.WorkflowStep;
import cn.com.css.biz.workflow.engine.WorkflowNodeHandler;
import cn.com.css.biz.workflow.engine.WorkflowNodeRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 步骤编排校验：节点合法性、重复、失败策略、启用条件与依赖顺序。
 * 校验口径与执行引擎一致，保存与发布共用；依赖顺序问题只提示警告，不阻断保存。
 */
@Component
@RequiredArgsConstructor
public class WorkflowStepValidator {

    private static final Pattern HAS_KEY = Pattern.compile("hasKey\\('([^']+)'\\)");

    private final WorkflowNodeRegistry registry;

    public WorkflowStepValidationVO validate(List<WorkflowStep> steps) {
        WorkflowStepValidationVO validation = new WorkflowStepValidationVO();
        if (steps == null || steps.isEmpty()) {
            validation.getErrors().add("至少配置一个执行步骤");
            validation.setValid(false);
            return validation;
        }
        Set<String> allKeys = registry.allContextKeys();
        Set<String> seen = new LinkedHashSet<>();
        for (int i = 0; i < steps.size(); i++) {
            WorkflowStep step = steps.get(i);
            String code = step.getNodeCode();
            String position = "第 " + (i + 1) + " 个步骤";
            if (code == null || code.isBlank()) {
                validation.getErrors().add(position + "的节点编码为空");
                continue;
            }
            if (WorkflowNodeTypes.CONTROL.contains(code)) {
                validation.getErrors().add(position + "使用了控制节点 " + code + "，步骤编排不支持分支与子流程控制节点");
                continue;
            }
            if (!registry.supports(code)) {
                validation.getErrors().add(position + "使用了未注册的节点：" + code);
                continue;
            }
            if (!seen.add(code)) {
                validation.getErrors().add("节点重复出现：" + code + "（同一节点在一个流程中只能配置一次）");
            }
            if (step.getPolicy() != null && !step.getPolicy().isBlank()
                    && WorkflowNodePolicies.parse(step.getPolicy()) == null) {
                validation.getErrors().add("节点 " + code + " 的失败策略非法：" + step.getPolicy());
            }
            if (step.getEnabledWhen() != null && !step.getEnabledWhen().isBlank()) {
                Matcher matcher = HAS_KEY.matcher(step.getEnabledWhen().trim());
                if (!matcher.matches()) {
                    validation.getErrors().add("节点 " + code + " 的启用条件仅支持 hasKey('上下文键')");
                } else if (!allKeys.contains(matcher.group(1))) {
                    validation.getErrors().add("节点 " + code + " 的启用条件引用了未定义的上下文键：" + matcher.group(1));
                }
            }
        }

        // 依赖顺序提示：依赖键尚未由前序步骤产出时，执行期该步骤会被跳过
        Set<String> produced = new HashSet<>(WorkflowNodeRegistry.BASE_KEYS);
        // 结果聚合的 branches 由引擎按前序步骤输出注入，不属于任何节点产出
        produced.add("branches");
        for (WorkflowStep step : steps) {
            if (step.getNodeCode() == null || !registry.supports(step.getNodeCode())) {
                continue;
            }
            WorkflowNodeHandler handler = registry.require(step.getNodeCode());
            for (String key : handler.consumes()) {
                if (!produced.contains(key)) {
                    validation.getWarnings().add("节点 " + step.getNodeCode()
                            + " 依赖的上下文键 " + key + " 尚未由前序步骤产出，执行时将被跳过");
                }
            }
            produced.addAll(handler.produces());
        }
        validation.setValid(validation.getErrors().isEmpty());
        return validation;
    }
}
