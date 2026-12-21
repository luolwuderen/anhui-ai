package cn.com.css.biz.workflow.engine;

import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 断点调试状态快照：暂停时保存已执行节点、连线状态与输出，继续执行时恢复。
 */
@Data
public class WorkflowDebugState {

    private Map<String, String> nodeStates = new LinkedHashMap<>();
    private Map<String, String> edgeStates = new LinkedHashMap<>();
    private Map<String, Map<String, Object>> outputs = new LinkedHashMap<>();
    private List<NodeTrace> traces = new ArrayList<>();
    private List<String> tracedNodes = new ArrayList<>();
    private Map<String, Object> workflowInput = new LinkedHashMap<>();
    private boolean aborted;
    private boolean partial;
    private String endNodeId;
    private long elapsedMs;
}
