package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 工作流运行记录：保存入参、出参、节点追踪与耗时。
 */
@Data
@TableName("biz_workflow_run")
public class BizWorkflowRun {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long workflowId;
    private String workflowName;
    private String workflowVersion;
    private String runNo;
    private String triggerType;
    /** 业务绑定类型：TASK_RUN 表示由任务执行触发，终态回写任务执行轮次 */
    private String bizType;
    /** 业务绑定主键，随 bizType 解释 */
    private Long bizId;
    private String status;
    private Integer nodeCount;
    private Long durationMs;
    private String inputJson;
    private String outputJson;
    private String traceJson;
    private String errorMessage;
    private String breakpointsJson;
    private String debugStateJson;
    private String definitionJson;
    private String pendingNodeId;
    private Integer paused;
    private String operator;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private LocalDateTime createTime;
}
