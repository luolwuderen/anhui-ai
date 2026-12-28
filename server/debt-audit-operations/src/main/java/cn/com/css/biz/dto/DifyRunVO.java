package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Dify 运行记录视图：本系统运行编号 + Dify 运行编号、出参与逐节点执行结果。
 */
@Data
public class DifyRunVO {

    private Long id;
    private String runNo;
    private Long workflowId;
    private String bizType;
    private Long bizId;
    private String appId;
    private String taskId;
    private String difyRunId;
    private String responseMode;
    private String status;
    private Map<String, Object> inputs;
    private Map<String, Object> outputs;
    private List<Map<String, Object>> steps;
    private String errorMessage;
    private Long elapsedMs;
    private Long totalTokens;
    private Integer totalSteps;
    private String operator;
    private LocalDateTime createTime;
}
