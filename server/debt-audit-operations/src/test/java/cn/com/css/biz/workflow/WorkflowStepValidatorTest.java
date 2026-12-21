package cn.com.css.biz.workflow;

import cn.com.css.biz.dto.WorkflowStepValidationVO;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodePolicies;
import cn.com.css.biz.workflow.dsl.WorkflowStep;
import cn.com.css.biz.workflow.engine.WorkflowNodeHandler;
import cn.com.css.biz.workflow.engine.WorkflowNodeRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class WorkflowStepValidatorTest {

    private final WorkflowStepValidator validator = new WorkflowStepValidator(new WorkflowNodeRegistry(List.of(
            new FakeHandler("input", Set.of(), Set.of("files")),
            new FakeHandler("parse", Set.of("files"), Set.of("text", "documents")),
            new FakeHandler("agg", Set.of("branches"), Set.of("riskLevel")))));

    @Test
    @DisplayName("合法步骤：顺序满足依赖时校验通过且无警告")
    void acceptsOrderedSteps() {
        WorkflowStepValidationVO validation = validator.validate(List.of(step("input"), step("parse"), step("agg")));

        assertThat(validation.isValid()).isTrue();
        assertThat(validation.getErrors()).isEmpty();
        assertThat(validation.getWarnings()).isEmpty();
    }

    @Test
    @DisplayName("依赖顺序：消费键尚未产出时只给出警告，不阻断保存")
    void warnsWhenConsumeNotProduced() {
        WorkflowStepValidator ordered = new WorkflowStepValidator(new WorkflowNodeRegistry(List.of(
                new FakeHandler("tag", Set.of("riskLevel"), Set.of("conclusion")),
                new FakeHandler("rule", Set.of(), Set.of("riskLevel")))));

        WorkflowStepValidationVO validation = ordered.validate(List.of(step("tag"), step("rule")));

        assertThat(validation.isValid()).isTrue();
        assertThat(validation.getWarnings()).anyMatch(text -> text.contains("riskLevel"));
    }

    @Test
    @DisplayName("重复节点、未注册节点、控制节点、非法策略与条件均报错")
    void rejectsInvalidSteps() {
        WorkflowStep duplicate = step("input");
        WorkflowStep unknown = step("unknown");
        WorkflowStep control = step("fork");
        WorkflowStep badPolicy = step("parse");
        badPolicy.setPolicy("CONTINUE");
        WorkflowStep badCondition = step("agg");
        badCondition.setEnabledWhen("files != null");
        WorkflowStep unknownKey = step("agg");
        unknownKey.setEnabledWhen("hasKey('notExisted')");

        WorkflowStepValidationVO validation = validator.validate(List.of(
                duplicate, duplicate, unknown, control, badPolicy, badCondition, unknownKey));

        assertThat(validation.isValid()).isFalse();
        assertThat(String.join("；", validation.getErrors()))
                .contains("重复")
                .contains("未注册")
                .contains("控制节点")
                .contains("失败策略非法")
                .contains("仅支持 hasKey")
                .contains("未定义的上下文键");
    }

    @Test
    @DisplayName("空步骤：校验不通过")
    void rejectsEmptySteps() {
        WorkflowStepValidationVO validation = validator.validate(List.of());

        assertThat(validation.isValid()).isFalse();
        assertThat(validation.getErrors()).contains("至少配置一个执行步骤");
    }

    private WorkflowStep step(String code) {
        WorkflowStep step = new WorkflowStep();
        step.setNodeCode(code);
        step.setConfig(new LinkedHashMap<>());
        return step;
    }

    private record FakeHandler(String code, Set<String> consumes, Set<String> produces)
            implements WorkflowNodeHandler {

        @Override
        public Set<String> types() {
            return Set.of(code);
        }

        @Override
        public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input,
                                          Map<String, Object> context) {
            return new LinkedHashMap<>();
        }

        @Override
        public Set<String> consumes() {
            return consumes;
        }

        @Override
        public Set<String> produces() {
            return produces;
        }

        @Override
        public String defaultPolicy() {
            return WorkflowNodePolicies.FAIL_FAST;
        }
    }
}
