package cn.com.css.biz.workflow.engine;

import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 节点执行追踪：记录状态、耗时、输入输出与失败原因，供调试与执行追踪视图使用。
 */
@Data
public class NodeTrace {

    public static final String SUCCESS = "SUCCESS";
    public static final String FAILED = "FAILED";
    public static final String SKIPPED = "SKIPPED";

    private String nodeId;
    private String nodeType;
    private String nodeName;
    private String status;
    private String error;
    private int attempts;
    private long startEpochMs;
    private long durationMs;
    private Map<String, Object> input = new LinkedHashMap<>();
    private Map<String, Object> output = new LinkedHashMap<>();
    private List<NodeTraceLog> logs = new ArrayList<>();
}
