package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 任务自动触发派发记录：一次「批次数据就绪 / 新项目入库」事件对应一个任务一条记录，
 * 由唯一键（任务 + 事件 + 事件键）保证同一批次不重复触发。
 */
@Data
@TableName("biz_task_trigger")
public class BizTaskTrigger {

    /** 待派发：到达计划时间后由调度领取 */
    public static final String STATUS_PENDING = "PENDING";
    /** 派发中：已被调度领取，避免并发重复触发 */
    public static final String STATUS_FIRING = "FIRING";
    /** 已触发：执行轮次已创建 */
    public static final String STATUS_DONE = "DONE";
    /** 触发失败：重试次数用尽 */
    public static final String STATUS_FAILED = "FAILED";
    /** 已取消：任务删除、未发布或关闭自动执行 */
    public static final String STATUS_CANCELLED = "CANCELLED";

    public static final String EVENT_BATCH_READY = "BATCH_READY";
    public static final String EVENT_PROJECT_NEW = "PROJECT_NEW";
    public static final String EVENT_MATERIAL_READY = "MATERIAL_READY";

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long taskId;
    private String triggerEvent;
    private String eventKey;
    private String eventBatch;
    /** JSON 数组文本：本次 PROJECT_NEW 事件新归集的项目 ID；为空表示全量触发。 */
    private String projectIds;
    private Integer delayMinutes;
    private LocalDateTime dueTime;
    private String status;
    private Integer attempts;
    private Long runId;
    private String message;
    private LocalDateTime fireTime;
    private Long tenantId;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
