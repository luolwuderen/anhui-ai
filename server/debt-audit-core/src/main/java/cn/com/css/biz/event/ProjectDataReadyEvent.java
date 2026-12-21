package cn.com.css.biz.event;

import java.time.LocalDateTime;

/**
 * 项目数据就绪事件：由数据抽取（批次级）与项目材料补齐（项目级）发布，
 * 供任务自动触发（AUTO）消费。
 *
 * @param eventType    事件类型，见 {@link #BATCH_READY}、{@link #PROJECT_NEW}、{@link #MATERIAL_READY}
 * @param eventKey     事件键，用于任务侧幂等去重（同一任务 + 事件类型 + 事件键只触发一次）
 * @param eventBatch   事件描述，便于排查（批次号或项目名）
 * @param syncLogId    抽取同步日志 ID，材料事件为空
 * @param successCount 本次就绪项目数，材料事件固定为 1
 * @param failCount    本次失败项目数，材料事件固定为 0
 * @param projectId    项目级事件对应的项目 ID，批次级事件为空
 * @param occurredAt   事件发生时间
 */
public record ProjectDataReadyEvent(String eventType, String eventKey, String eventBatch,
                                    Long syncLogId, int successCount, int failCount,
                                    Long projectId, LocalDateTime occurredAt) {

    /** 批次数据就绪：一次抽取批次落库成功。 */
    public static final String BATCH_READY = "BATCH_READY";
    /** 新项目入库：抽取批次中新增项目。 */
    public static final String PROJECT_NEW = "PROJECT_NEW";
    /** 申报材料补齐：项目必传材料全部上传。 */
    public static final String MATERIAL_READY = "MATERIAL_READY";
}
