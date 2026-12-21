package cn.com.css.biz.workflow.engine;

import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 步骤执行轨迹：逐步骤记录执行顺序、状态、输入输出与失败原因，用于落库节点轨迹并回放。
 */
@Data
public class StepTrace {

    public static final String SUCCESS = "SUCCESS";
    public static final String FAILED = "FAILED";
    public static final String SKIPPED = "SKIPPED";

    private Long stepId;
    private String nodeCode;
    private String nodeName;
    private int order;
    private String status;
    private String error;
    private int attempts;
    private long startEpochMs;
    private long durationMs;
    private Map<String, Object> input = new LinkedHashMap<>();
    private Map<String, Object> output = new LinkedHashMap<>();
    private List<NodeTraceLog> logs = new ArrayList<>();
}
