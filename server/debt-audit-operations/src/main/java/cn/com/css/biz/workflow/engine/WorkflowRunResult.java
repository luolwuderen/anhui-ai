package cn.com.css.biz.workflow.engine;

import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 流程执行结果。
 */
@Data
public class WorkflowRunResult {

    public static final String RUNNING = "RUNNING";
    public static final String SUCCESS = "SUCCESS";
    public static final String PARTIAL = "PARTIAL";
    public static final String FAILED = "FAILED";
    public static final String PAUSED = "PAUSED";
    public static final String CANCELLED = "CANCELLED";
    public static final String INTERRUPTED = "INTERRUPTED";

    private String status;
    private Map<String, Object> output = new LinkedHashMap<>();
    private String error;
    private long durationMs;
    private List<NodeTrace> trace = new ArrayList<>();
    /** 有序步骤执行的逐步骤轨迹；图形编排执行时为空 */
    private List<StepTrace> stepTrace = new ArrayList<>();
    private boolean paused;
    private String pendingNodeId;
    private WorkflowDebugState state;
}
