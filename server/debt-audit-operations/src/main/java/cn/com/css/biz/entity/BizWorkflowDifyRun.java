package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Dify 工作流执行记录：本系统发起、Dify 侧执行的运行落库，含出参与逐节点结果。
 */
@Data
@TableName("biz_workflow_dify_run")
public class BizWorkflowDifyRun {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String runNo;
    private Long workflowId;
    private String appId;
    private String taskId;
    private String difyRunId;
    private String responseMode;
    private String status;
    private String inputsJson;
    private String outputsJson;
    private String stepsJson;
    private String errorMessage;
    private Long elapsedMs;
    private Long totalTokens;
    private Integer totalSteps;
    private String operator;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
