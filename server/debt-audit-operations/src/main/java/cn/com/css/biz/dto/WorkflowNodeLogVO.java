package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 节点执行轨迹：运行内单个步骤的状态、输入输出摘要、失败原因与耗时。
 */
@Data
public class WorkflowNodeLogVO {

    private Long id;
    private Long runId;
    private String traceId;
    private String nodeCode;
    private String nodeName;
    private Integer stepOrder;
    private String status;
    private String inputSummary;
    private String outputSummary;
    private String errorMessage;
    private Long durationMs;
    private LocalDateTime startTime;
}
