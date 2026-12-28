package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_task_run")
public class BizTaskRun {

    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_INTERRUPTED = "INTERRUPTED";

    /** 执行引擎：绑定工作流，按流程节点真实执行 */
    public static final String ENGINE_WORKFLOW = "WORKFLOW";
    /** 执行引擎：内置执行器（未绑定工作流时的历史行为） */
    public static final String ENGINE_BUILTIN = "BUILTIN";

    /** 执行范围：整份任务清单 / 仅事件新增项目 */
    public static final String SCOPE_FULL = "FULL";
    public static final String SCOPE_INCREMENTAL = "INCREMENTAL";

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long taskId;
    private Integer roundNo;
    private String status;
    /** 对应工作流运行编号，仅工作流引擎有值 */
    private Long workflowRunId;
    /** 执行引擎：WORKFLOW / BUILTIN */
    private String engine;
    /** 执行范围：FULL / INCREMENTAL */
    private String execScope;
    private String errorMessage;
    private Integer totalCount;
    private Integer passCount;
    private Integer failCount;
    private Integer insufficientCount;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private LocalDateTime createTime;
}
