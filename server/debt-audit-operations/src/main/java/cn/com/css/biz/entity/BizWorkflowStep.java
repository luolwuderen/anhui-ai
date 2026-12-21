package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 工作流有序步骤：执行顺序、启用条件、失败策略、节点配置与画布坐标。
 * 步骤模式（biz_workflow.pipeline_mode=STEP）下引擎按 step_order 顺序执行。
 */
@Data
@TableName("biz_workflow_step")
public class BizWorkflowStep {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long workflowId;
    /** 节点编码，对应已注册的节点处理器类型 */
    private String nodeCode;
    private String nodeName;
    private Integer stepOrder;
    /** 启用条件表达式，当前支持 hasKey('上下文键')，为空表示始终执行 */
    private String enabledWhen;
    /** 失败策略 FAIL_FAST / SKIP / RETRY，为空取节点默认策略 */
    private String policy;
    private String configJson;
    private Integer layoutX;
    private Integer layoutY;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
