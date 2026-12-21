package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 工作流节点执行轨迹：每次运行逐步记录状态、输入输出摘要、错误与耗时。
 */
@Data
@TableName("biz_workflow_node_log")
public class BizWorkflowNodeLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long runId;
    private String traceId;
    private Long workflowId;
    private String nodeCode;
    private String nodeName;
    private Integer stepOrder;
    private String status;
    private String inputSummary;
    private String outputSummary;
    private String errorMessage;
    private Long durationMs;
    private LocalDateTime startTime;
    private LocalDateTime createTime;
}
