package cn.com.css.biz.dto;

import cn.com.css.biz.workflow.engine.NodeTrace;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工作流运行记录。
 */
@Data
public class WorkflowRunVO {

    private Long id;
    private String runNo;
    private Long workflowId;
    private String workflowName;
    private String workflowVersion;
    private String status;
    private String triggerType;
    private String operator;
    private Integer nodeCount;
    private Long durationMs;
    private Map<String, Object> input = new LinkedHashMap<>();
    private Map<String, Object> output = new LinkedHashMap<>();
    private String error;
    private List<NodeTrace> trace = new ArrayList<>();
    private Boolean paused;
    private String pendingNodeId;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private LocalDateTime createTime;
}
