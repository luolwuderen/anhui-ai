package cn.com.css.biz.workflow.engine;

import cn.com.css.biz.dto.WorkflowNodeSpecVO;
import cn.com.css.biz.workflow.dsl.WorkflowNodePolicies;
import cn.com.css.common.exception.BizException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * 节点注册表：按节点编码索引全部 {@link WorkflowNodeHandler}，提供节点目录与上下文键集合。
 * 步骤编排的节点合法性、条件校验与依赖提示都以此为准。
 */
@Component
public class WorkflowNodeRegistry {

    /** 流程入参天然具备的上下文键，条件表达式可直接引用 */
    public static final Set<String> BASE_KEYS = Set.of(
            "projectId", "projectCode", "projectName", "files", "text", "query");

    private final Map<String, WorkflowNodeHandler> handlers = new LinkedHashMap<>();

    public WorkflowNodeRegistry(List<WorkflowNodeHandler> beans) {
        for (WorkflowNodeHandler handler : beans) {
            for (String type : handler.types()) {
                handlers.put(type, handler);
            }
        }
    }

    public Set<String> codes() {
        return new TreeSet<>(handlers.keySet());
    }

    public boolean supports(String code) {
        return code != null && handlers.containsKey(code);
    }

    public WorkflowNodeHandler require(String code) {
        WorkflowNodeHandler handler = handlers.get(code);
        if (handler == null) {
            throw new BizException("节点类型未注册处理器：" + code);
        }
        return handler;
    }

    public WorkflowNodeHandler find(String code) {
        return code == null ? null : handlers.get(code);
    }

    /** 节点目录：画布与步骤编排共用的节点面板数据来源。 */
    public List<WorkflowNodeSpecVO> specs() {
        List<WorkflowNodeSpecVO> specs = new ArrayList<>();
        for (String code : codes()) {
            WorkflowNodeHandler handler = require(code);
            WorkflowNodeSpecVO spec = new WorkflowNodeSpecVO();
            spec.setCode(code);
            spec.setName(handler.label());
            spec.setDescription(handler.description());
            spec.setDefaultPolicy(handler.defaultPolicy());
            spec.setConsumes(new ArrayList<>(handler.consumes()));
            spec.setProduces(new ArrayList<>(handler.produces()));
            spec.setPolicies(new ArrayList<>(WorkflowNodePolicies.ALL));
            List<String> examples = new ArrayList<>();
            for (String key : handler.consumes()) {
                examples.add("hasKey('" + key + "')");
            }
            spec.setConditionExamples(examples);
            specs.add(spec);
        }
        return specs;
    }

    /** 全部已知上下文键：流程入参键 + 各节点声明消费/产出的键。 */
    public Set<String> allContextKeys() {
        Set<String> keys = new LinkedHashSet<>(BASE_KEYS);
        for (WorkflowNodeHandler handler : new LinkedHashSet<>(handlers.values())) {
            keys.addAll(handler.consumes());
            keys.addAll(handler.produces());
        }
        return keys;
    }

    /** 供校验提示使用：已知节点编码集合。 */
    public Collection<String> registeredCodes() {
        return codes();
    }
}
