package cn.com.css.biz.event;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 项目数据就绪事件：由项目导入（项目级 ID 清单）、数据抽取批次（批次级）与项目材料补齐（项目级）发布，
 * 供任务自动触发（AUTO）消费。
 *
 * @param eventType    事件类型，见 {@link #BATCH_READY}、{@link #PROJECT_NEW}、{@link #MATERIAL_READY}
 * @param eventKey     事件键，用于任务侧幂等去重（同一任务 + 事件类型 + 事件键只触发一次）
 * @param eventBatch   事件描述，便于排查（批次号或项目名）
 * @param syncLogId    抽取同步日志 ID，材料/导入事件为空
 * @param successCount 本次就绪项目数，材料事件固定为 1
 * @param failCount    本次失败项目数，材料事件固定为 0
 * @param projectId    项目级事件对应的项目 ID；批次级事件为空
 * @param projectIds   本次事件覆盖的正式项目 ID 清单；批次级事件可为空，项目级事件至少包含 {@code projectId}
 * @param occurredAt   事件发生时间
 */
public record ProjectDataReadyEvent(String eventType, String eventKey, String eventBatch,
                                    Long syncLogId, int successCount, int failCount,
                                    Long projectId, List<Long> projectIds,
                                    LocalDateTime occurredAt) {

    /** 批次数据就绪：一次抽取批次落库成功。 */
    public static final String BATCH_READY = "BATCH_READY";
    /** 新项目入库：正式项目导入成功（候选池抽取只发批次就绪，不在候选入库时触发）。 */
    public static final String PROJECT_NEW = "PROJECT_NEW";
    /** 申报材料补齐：项目必传材料全部上传。 */
    public static final String MATERIAL_READY = "MATERIAL_READY";

    public ProjectDataReadyEvent(String eventType, String eventKey, String eventBatch,
                                 Long syncLogId, int successCount, int failCount,
                                 Long projectId, LocalDateTime occurredAt) {
        this(eventType, eventKey, eventBatch, syncLogId, successCount, failCount,
                projectId, projectId == null ? List.of() : List.of(projectId), occurredAt);
    }

    /** 事件覆盖的正式项目 ID；兼容未显式传清单的历史构造方式。 */
    public List<Long> effectiveProjectIds() {
        if (projectIds != null && !projectIds.isEmpty()) {
            return projectIds;
        }
        return projectId == null ? List.of() : List.of(projectId);
    }
}
