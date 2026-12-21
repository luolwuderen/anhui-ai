package cn.com.css.biz.workflow.node;

import cn.com.css.biz.dify.DifyConfig;
import cn.com.css.biz.dify.DifyConfigProvider;
import cn.com.css.biz.dto.DifyRunRequest;
import cn.com.css.biz.dto.DifyRunVO;
import cn.com.css.biz.service.DifyWorkflowService;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodePolicies;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.engine.WorkflowNodeHandler;
import cn.com.css.common.exception.BizException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dify 工作流节点：把 Dify 应用当作本地编排里的一个业务节点调用。
 *
 * <p>入参来自节点配置 {@code inputs}（JSON 对象，可用 {@code {{key}}} 引用上游入参）；
 * 未配置模板时按项目、正文、检索问题等固定字段透传。执行结果写入 {@code difyOutput} 与运行编号，
 * 未配置 Dify 时不发起调用，输出降级说明并按 SKIP 继续，避免一处未配置阻断整条流程。
 */
@Component
public class DifyWorkflowNodeHandler implements WorkflowNodeHandler {

    private static final Logger log = LoggerFactory.getLogger(DifyWorkflowNodeHandler.class);

    /** 透传正文上限：Dify 侧输入变量有长度限制，完整正文已在知识库留档 */
    private static final int TEXT_LIMIT = 4_000;
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*([\\w.-]+)\\s*}}");

    /** 未配置输入模板时向下游透传的字段（与开始节点常用变量对齐）。 */
    private static final List<String> PASSTHROUGH_KEYS = List.of(
            "projectId", "projectCode", "projectName", "text", "content", "query", "question");

    private final DifyWorkflowService difyWorkflowService;
    private final DifyConfigProvider configProvider;
    private final ObjectMapper objectMapper;

    public DifyWorkflowNodeHandler(DifyWorkflowService difyWorkflowService,
                                   DifyConfigProvider configProvider,
                                   ObjectMapper objectMapper) {
        this.difyWorkflowService = difyWorkflowService;
        this.configProvider = configProvider;
        this.objectMapper = objectMapper;
    }

    @Override
    public Set<String> types() {
        return Set.of(WorkflowNodeTypes.DIFY);
    }

    @Override
    public String label() {
        return "Dify 工作流";
    }

    @Override
    public String description() {
        return "调用 Dify 工作流应用：按输入模板传参，回填出参、运行编号与耗时";
    }

    @Override
    public Set<String> produces() {
        return Set.of("difyOutput", "difyRunId", "difyStatus");
    }

    @Override
    public String defaultPolicy() {
        return WorkflowNodePolicies.SKIP;
    }

    @Override
    public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input, Map<String, Object> context) {
        Map<String, Object> output = NodeSupport.passthrough(input);
        DifyConfig config = configProvider.current();
        if (!config.enabled() || !config.configured()) {
            output.put("degraded", true);
            output.put("difyStatus", "UNCONFIGURED");
            output.put("message", "未配置 Dify（dify.enabled / dify.api.base-url / dify.app.id / dify.api.key），"
                    + "节点「" + node.getName() + "」未发起调用");
            return output;
        }
        Map<String, Object> inputs = resolveInputs(node, input);
        DifyRunRequest request = new DifyRunRequest();
        request.setInputs(inputs);
        DifyRunVO run = difyWorkflowService.run(request);
        if (!"SUCCEEDED".equalsIgnoreCase(run.getStatus())) {
            throw new BizException("Dify 工作流执行未成功（" + run.getStatus() + "）："
                    + (run.getErrorMessage() == null ? "未返回失败原因" : run.getErrorMessage()));
        }
        output.put("difyRunId", run.getDifyRunId() == null ? run.getRunNo() : run.getDifyRunId());
        output.put("difyRunNo", run.getRunNo());
        output.put("difyStatus", run.getStatus());
        output.put("difyElapsedMs", run.getElapsedMs());
        output.put("difyOutput", run.getOutputs() == null ? Map.of() : run.getOutputs());
        output.put("degraded", false);
        output.put("message", "Dify 工作流执行成功，运行编号 " + run.getRunNo());
        return output;
    }

    /** 解析节点输入：配置了 inputs 模板按模板取值，否则按固定字段透传。 */
    private Map<String, Object> resolveInputs(WorkflowNode node, Map<String, Object> input) {
        Map<String, Object> source = input == null ? Map.of() : input;
        String template = NodeSupport.config(node, "inputs");
        if (template == null) {
            Map<String, Object> inputs = new LinkedHashMap<>();
            for (String key : PASSTHROUGH_KEYS) {
                Object value = source.get(key);
                if (value != null) {
                    inputs.put(key, limit(value));
                }
            }
            return inputs;
        }
        Map<String, Object> parsed;
        try {
            parsed = objectMapper.readValue(template, new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (Exception e) {
            throw new BizException("Dify 节点「" + node.getName() + "」的输入模板不是合法 JSON 对象：" + e.getMessage());
        }
        Map<String, Object> inputs = new LinkedHashMap<>();
        parsed.forEach((key, value) -> inputs.put(key, resolveValue(value, source)));
        return inputs;
    }

    /** 字符串值替换 {{key}} 占位符；占位符未命中时保留原样，便于在 Dify 侧发现变量名写错。 */
    private Object resolveValue(Object value, Map<String, Object> source) {
        if (!(value instanceof String text)) {
            return value;
        }
        Matcher matcher = PLACEHOLDER.matcher(text);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            Object replacement = source.get(matcher.group(1));
            matcher.appendReplacement(result, Matcher.quoteReplacement(
                    replacement == null ? matcher.group() : limit(replacement).toString()));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private static Object limit(Object value) {
        if (value instanceof String text && text.length() > TEXT_LIMIT) {
            return NodeSupport.truncate(text, TEXT_LIMIT);
        }
        return value;
    }
}
