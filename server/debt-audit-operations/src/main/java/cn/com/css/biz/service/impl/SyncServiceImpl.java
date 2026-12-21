package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.SyncLogItemVO;
import cn.com.css.biz.dto.SyncOverviewVO;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizProjectCandidate;
import cn.com.css.biz.entity.BizSyncCursor;
import cn.com.css.biz.entity.BizSyncLog;
import cn.com.css.biz.entity.BizSyncLogItem;
import cn.com.css.biz.entity.BizSyncResult;
import cn.com.css.biz.entity.BizSyncResultError;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.integration.IntegratedDebtClient;
import cn.com.css.biz.integration.IntegratedProjectAdapter;
import cn.com.css.biz.integration.IntegrationConfigProvider;
import cn.com.css.biz.integration.IntegrationException;
import cn.com.css.biz.integration.IntegrationPage;
import cn.com.css.biz.integration.IntegrationPushAck;
import cn.com.css.biz.mapper.BizProjectCandidateMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizSyncCursorMapper;
import cn.com.css.biz.mapper.BizSyncLogItemMapper;
import cn.com.css.biz.mapper.BizSyncLogMapper;
import cn.com.css.biz.mapper.BizSyncResultErrorMapper;
import cn.com.css.biz.mapper.BizSyncResultMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectMapper;
import cn.com.css.biz.service.SyncService;
import cn.com.css.biz.event.ProjectDataReadyEvent;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link SyncService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class SyncServiceImpl implements SyncService {

    private static final Logger LOG = LoggerFactory.getLogger(SyncServiceImpl.class);

    private static final DateTimeFormatter BATCH_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");
    private static final DateTimeFormatter CURSOR_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    /** 单次抽取最多翻页数，防止上游 hasNext 异常时死循环。 */
    private static final int MAX_PAGES = 200;
    /** 单次回传 / 重推最多处理的轮次项目数。 */
    private static final int MAX_PUSH_ITEMS = 500;
    private static final int MESSAGE_MAX = 500;

    private final BizSyncLogMapper syncLogMapper;
    private final BizSyncCursorMapper syncCursorMapper;
    private final BizSyncResultMapper syncResultMapper;
    private final BizProjectCandidateMapper candidateMapper;
    private final BizTaskRunProjectMapper runProjectMapper;
    private final BizSyncLogItemMapper syncLogItemMapper;
    private final BizProjectMapper projectMapper;
    private final BizSyncResultErrorMapper resultErrorMapper;
    private final SysParamMapper paramMapper;
    private final IntegratedDebtClient client;
    private final IntegratedProjectAdapter adapter;
    private final IntegrationConfigProvider configProvider;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public PageResult<SyncLogItemVO> page(PageQuery query, String keyword, String batch,
                                          String direction, String status) {
        Page<SyncLogItemVO> page = new Page<>(query.safePageNum(), query.safePageSize());
        IPage<SyncLogItemVO> result = syncLogItemMapper.selectItemPage(page, keyword, batch, direction, status);
        return PageResult.of(result.getTotal(), result.getRecords());
    }

    @Override
    public List<String> batches() {
        return syncLogItemMapper.selectBatches();
    }

    @Override
    public SyncOverviewVO overview() {
        SyncOverviewVO vo = new SyncOverviewVO();
        vo.setCursors(syncCursorMapper.selectList(new LambdaQueryWrapper<BizSyncCursor>()
                .orderByAsc(BizSyncCursor::getId)));
        vo.setPendingProjects(candidateMapper.selectCount(new LambdaQueryWrapper<BizProjectCandidate>()
                .eq(BizProjectCandidate::getImported, 0)));
        vo.setPendingResults(runProjectMapper.selectCount(new LambdaQueryWrapper<BizTaskRunProject>()
                .eq(BizTaskRunProject::getReviewStatus, BizTaskRunProject.REVIEW_DONE)
                .notInSql(BizTaskRunProject::getId, "select run_project_id from biz_sync_result")));
        vo.setRetryableResults(resultErrorMapper.countRetryable());
        vo.setLastInbound(selectLatest(BizSyncLog.DIRECTION_IN));
        vo.setLastOutbound(selectLatest(BizSyncLog.DIRECTION_OUT));
        return vo;
    }

    @Override
    public boolean autoPullEnabled() {
        SysParam param = findParam("sync.pull.enabled");
        if (param == null || param.getParamValue() == null) {
            return false;
        }
        String value = param.getParamValue().trim();
        return "1".equals(value) || "true".equalsIgnoreCase(value);
    }

    @Override
    public BizSyncLog pull(Long userId) {
        return pull(userId, BizSyncLog.TRIGGER_MANUAL);
    }

    @Override
    public BizSyncLog pull(Long userId, String triggerType) {
        LocalDateTime startAt = LocalDateTime.now();
        long startMs = System.currentTimeMillis();
        BizSyncLog log = newLog(BizSyncLog.DIRECTION_IN, BizSyncLog.TYPE_PROJECT, triggerType,
                "IN-" + startAt.format(BATCH_FORMAT), userId, startAt);
        List<ItemTrace> traces = new ArrayList<>();
        int total = 0;
        int success = 0;
        int fail = 0;
        LocalDateTime maxUpdated = null;
        try {
            if (!client.isConfigured()) {
                throw new IntegrationException(IntegrationException.NOT_CONFIGURED,
                        "未启用一体化对接或缺少接入地址 / 密钥，请先完成对接配置", false, null, "");
            }
            String cursor = cursorValue(BizSyncLog.TYPE_PROJECT);
            int pageSize = clamp(paramInt("sync.pull.page-size", configProvider.current().batchSize()), 1, 500);
            int pageNo = 1;
            while (pageNo <= MAX_PAGES) {
                IntegrationPage page = client.fetchPendingProjects(cursor, pageNo, pageSize);
                if (!page.requestId().isBlank()) {
                    log.setRequestId(page.requestId());
                }
                if (page.items().isEmpty()) {
                    break;
                }
                for (Map<String, Object> raw : page.items()) {
                    total++;
                    IntegratedProjectAdapter.CandidateMapping mapping = adapter.map(raw);
                    if (!mapping.valid()) {
                        fail++;
                        traces.add(candidateTrace(mapping, BizSyncLog.STATUS_FAILED, mapping.invalidReason()));
                        continue;
                    }
                    try {
                        upsertCandidate(mapping.candidate());
                    } catch (RuntimeException e) {
                        fail++;
                        traces.add(candidateTrace(mapping, BizSyncLog.STATUS_FAILED,
                                "写入候选池失败：" + reasonOf(e)));
                        continue;
                    }
                    success++;
                    if (mapping.updatedAt() != null
                            && (maxUpdated == null || mapping.updatedAt().isAfter(maxUpdated))) {
                        maxUpdated = mapping.updatedAt();
                    }
                    traces.add(candidateTrace(mapping, BizSyncLog.STATUS_SUCCESS, "已写入待导入候选池"));
                }
                if (!page.hasNext()) {
                    break;
                }
                pageNo++;
            }
            if (maxUpdated != null) {
                updateCursor(BizSyncLog.TYPE_PROJECT, maxUpdated);
            }
            log.setStatus(statusOf(success, fail));
            log.setMessage(pullMessage(total, success, fail, maxUpdated));
        } catch (IntegrationException e) {
            log.setErrorCode(e.code());
            log.setRequestId(e.requestId());
            log.setStatus(total == 0 ? BizSyncLog.STATUS_FAILED : BizSyncLog.STATUS_PARTIAL);
            log.setMessage(truncate(e.getMessage() + suffix(total, fail)));
            if (maxUpdated != null) {
                updateCursor(BizSyncLog.TYPE_PROJECT, maxUpdated);
            }
        } catch (RuntimeException e) {
            log.setErrorCode("INTERNAL");
            log.setStatus(total == 0 ? BizSyncLog.STATUS_FAILED : BizSyncLog.STATUS_PARTIAL);
            log.setMessage(truncate("抽取执行异常：" + reasonOf(e) + suffix(total, fail)));
        }
        log.setTotalCount(total);
        log.setSuccessCount(success);
        log.setFailCount(fail);
        BizSyncLog saved = persist(log, traces, startMs);
        publishDataReady(saved, success, fail);
        return saved;
    }

    /**
     * 抽取落库成功后发布「批次数据就绪 / 新项目入库」事件，由任务事件触发监听器派发 AUTO 任务；
     * 事件派发异常不影响抽取结果，只记录日志。
     */
    private void publishDataReady(BizSyncLog syncLog, int success, int fail) {
        if (success <= 0) {
            return;
        }
        String eventKey = syncLog.getBatchNo() == null ? String.valueOf(syncLog.getId()) : syncLog.getBatchNo();
        try {
            eventPublisher.publishEvent(new ProjectDataReadyEvent(ProjectDataReadyEvent.BATCH_READY,
                    eventKey, syncLog.getMessage(), syncLog.getId(), success, fail, null, LocalDateTime.now()));
            eventPublisher.publishEvent(new ProjectDataReadyEvent(ProjectDataReadyEvent.PROJECT_NEW,
                    eventKey, syncLog.getMessage(), syncLog.getId(), success, fail, null, LocalDateTime.now()));
        } catch (RuntimeException e) {
            LOG.warn("批次数据就绪事件派发失败：batch={}，{}", eventKey, e.getMessage());
        }
    }

    @Override
    public BizSyncLog push(Long userId) {
        return push(userId, BizSyncLog.TRIGGER_MANUAL);
    }

    @Override
    public BizSyncLog push(Long userId, String triggerType) {
        List<PushEntry> pending = pendingEntries();
        return executePush(userId, triggerType, pending, "OUT-");
    }

    @Override
    public BizSyncLog retryPush(Long userId) {
        List<Long> runProjectIds = resultErrorMapper.selectRetryableRunProjectIds(MAX_PUSH_ITEMS);
        if (runProjectIds == null || runProjectIds.isEmpty()) {
            return emptyLog(BizSyncLog.DIRECTION_OUT, BizSyncLog.TYPE_RESULT, BizSyncLog.TRIGGER_RETRY,
                    "OUT-RETRY-", userId, "无待重推的失败结果");
        }
        List<BizTaskRunProject> runProjects = runProjectMapper.selectBatchIds(runProjectIds);
        List<PushEntry> entries = new ArrayList<>();
        for (BizTaskRunProject item : runProjects) {
            entries.add(new PushEntry(item, projectMapper.selectById(item.getProjectId())));
        }
        entries.sort((left, right) -> left.runProject().getId().compareTo(right.runProject().getId()));
        return executePush(userId, BizSyncLog.TRIGGER_RETRY, entries, "OUT-RETRY-");
    }

    private BizSyncLog executePush(Long userId, String triggerType, List<PushEntry> pending, String prefix) {
        LocalDateTime startAt = LocalDateTime.now();
        long startMs = System.currentTimeMillis();
        BizSyncLog log = newLog(BizSyncLog.DIRECTION_OUT, BizSyncLog.TYPE_RESULT, triggerType,
                prefix + startAt.format(BATCH_FORMAT), userId, startAt);
        List<ItemTrace> traces = new ArrayList<>();
        if (pending.isEmpty()) {
            log.setStatus(BizSyncLog.STATUS_SUCCESS);
            log.setMessage("无待回传的评审结果");
            return persist(log, traces, startMs);
        }
        int success = 0;
        int fail = 0;
        int processed = 0;
        try {
            if (!client.isConfigured()) {
                throw new IntegrationException(IntegrationException.NOT_CONFIGURED,
                        "未启用一体化对接或缺少接入地址 / 密钥，请先完成对接配置", false, null, "");
            }
            int batchSize = clamp(configProvider.current().batchSize(), 1, 500);
            while (processed < pending.size()) {
                int to = Math.min(processed + batchSize, pending.size());
                List<PushEntry> chunk = pending.subList(processed, to);
                List<Map<String, Object>> payload = new ArrayList<>();
                for (PushEntry entry : chunk) {
                    payload.add(payloadOf(entry));
                }
                IntegrationPushAck ack = client.pushResults(payload);
                if (!ack.requestId().isBlank()) {
                    log.setRequestId(ack.requestId());
                }
                int accepted = Math.max(0, ack.accepted());
                Map<Long, RemoteError> remoteErrors = remoteErrors(ack.errors());
                for (PushEntry entry : chunk) {
                    Long runProjectId = entry.runProject().getId();
                    RemoteError remoteError = remoteErrors.get(runProjectId);
                    if (remoteError != null) {
                        fail++;
                        String reason = "上游拒收：" + remoteError.message();
                        recordError(log.getBatchNo(), runProjectId, remoteError.code(), reason);
                        traces.add(entryTrace(entry, BizSyncLog.STATUS_FAILED, reason));
                    } else if (accepted > 0) {
                        accepted--;
                        success++;
                        saveResult(entry.runProject(), ack.receiptNo());
                        traces.add(entryTrace(entry, BizSyncLog.STATUS_SUCCESS,
                                "已回传" + (ack.receiptNo().isBlank() ? "" : "，回执 " + ack.receiptNo())));
                    } else {
                        fail++;
                        String reason = "上游未确认受理（受理 " + ack.accepted() + " 条，失败 " + ack.failed() + " 条）";
                        recordError(log.getBatchNo(), runProjectId, "NOT_ACCEPTED", reason);
                        traces.add(entryTrace(entry, BizSyncLog.STATUS_FAILED, reason));
                    }
                }
                processed = to;
            }
            log.setStatus(statusOf(success, fail));
            log.setMessage(pushMessage(success, fail, pending.size()));
            if (success > 0) {
                updateCursor(BizSyncLog.TYPE_RESULT, LocalDateTime.now());
            }
        } catch (IntegrationException e) {
            log.setErrorCode(e.code());
            log.setRequestId(e.requestId());
            for (PushEntry entry : pending.subList(processed, pending.size())) {
                fail++;
                String reason = "回传未执行：" + e.getMessage();
                recordError(log.getBatchNo(), entry.runProject().getId(), e.code(), reason);
                traces.add(entryTrace(entry, BizSyncLog.STATUS_FAILED, reason));
            }
            log.setStatus(success == 0 ? BizSyncLog.STATUS_FAILED : BizSyncLog.STATUS_PARTIAL);
            log.setMessage(truncate("回传失败：" + e.getMessage()
                    + "（成功 " + success + " 条，失败 " + fail + " 条）"));
        } catch (RuntimeException e) {
            log.setErrorCode("INTERNAL");
            for (PushEntry entry : pending.subList(processed, pending.size())) {
                fail++;
                String reason = "回传执行异常：" + reasonOf(e);
                recordError(log.getBatchNo(), entry.runProject().getId(), "INTERNAL", reason);
                traces.add(entryTrace(entry, BizSyncLog.STATUS_FAILED, reason));
            }
            log.setStatus(success == 0 ? BizSyncLog.STATUS_FAILED : BizSyncLog.STATUS_PARTIAL);
            log.setMessage(truncate("回传执行异常：" + reasonOf(e)
                    + "（成功 " + success + " 条，失败 " + fail + " 条）"));
        }
        log.setTotalCount(pending.size());
        log.setSuccessCount(success);
        log.setFailCount(fail);
        return persist(log, traces, startMs);
    }

    private List<PushEntry> pendingEntries() {
        List<BizTaskRunProject> pending = runProjectMapper.selectList(new LambdaQueryWrapper<BizTaskRunProject>()
                .eq(BizTaskRunProject::getReviewStatus, BizTaskRunProject.REVIEW_DONE)
                .notInSql(BizTaskRunProject::getId, "select run_project_id from biz_sync_result")
                .orderByAsc(BizTaskRunProject::getId)
                .last("limit " + MAX_PUSH_ITEMS));
        List<PushEntry> entries = new ArrayList<>();
        for (BizTaskRunProject item : pending) {
            entries.add(new PushEntry(item, projectMapper.selectById(item.getProjectId())));
        }
        return entries;
    }

    private void upsertCandidate(BizProjectCandidate incoming) {
        BizProjectCandidate existing = candidateMapper.selectOne(new LambdaQueryWrapper<BizProjectCandidate>()
                .eq(BizProjectCandidate::getProjectCode, incoming.getProjectCode())
                .last("limit 1"));
        if (existing == null) {
            candidateMapper.insert(incoming);
            return;
        }
        existing.setProjectName(incoming.getProjectName());
        existing.setRegion(incoming.getRegion());
        existing.setBatch(incoming.getBatch());
        existing.setUnit(incoming.getUnit());
        existing.setProjectType(incoming.getProjectType());
        existing.setFundField(incoming.getFundField());
        existing.setApplyAmount(incoming.getApplyAmount());
        existing.setSource(incoming.getSource());
        candidateMapper.updateById(existing);
    }

    private void saveResult(BizTaskRunProject item, String receiptNo) {
        BizSyncResult result = new BizSyncResult();
        result.setRunProjectId(item.getId());
        result.setProjectId(item.getProjectId());
        result.setReviewResult(item.getReviewResult());
        result.setPushTime(LocalDateTime.now());
        result.setReceiptNo(receiptNo);
        result.setStatus(BizSyncResult.STATUS_SUCCESS);
        result.setRetryCount(errorCount(item.getId()));
        syncResultMapper.insert(result);
    }

    private void recordError(String batchNo, Long runProjectId, String errorCode, String message) {
        BizSyncResultError error = new BizSyncResultError();
        error.setBatchNo(batchNo);
        error.setRunProjectId(runProjectId);
        error.setErrorCode(errorCode);
        error.setErrorMessage(truncate(message));
        error.setRetryCount(errorCount(runProjectId));
        error.setCreateTime(LocalDateTime.now());
        resultErrorMapper.insert(error);
    }

    private int errorCount(Long runProjectId) {
        long count = resultErrorMapper.selectCount(new LambdaQueryWrapper<BizSyncResultError>()
                .eq(BizSyncResultError::getRunProjectId, runProjectId));
        return (int) count;
    }

    private Map<String, Object> payloadOf(PushEntry entry) {
        BizTaskRunProject item = entry.runProject();
        BizProject project = entry.project();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("runProjectId", item.getId());
        putIfPresent(payload, "projectCode", project == null ? null : project.getProjectCode());
        putIfPresent(payload, "projectName", project == null ? null : project.getProjectName());
        putIfPresent(payload, "batch", project == null ? null : project.getBatch());
        putIfPresent(payload, "reviewResult", item.getReviewResult());
        putIfPresent(payload, "reviewOpinion", item.getReviewOpinion());
        putIfPresent(payload, "reviewerName", item.getReviewerName());
        putIfPresent(payload, "reviewTime", item.getReviewTime() == null
                ? null : item.getReviewTime().format(CURSOR_FORMAT));
        return payload;
    }

    private void putIfPresent(Map<String, Object> payload, String key, String value) {
        if (value != null && !value.isBlank()) {
            payload.put(key, value);
        }
    }

    private Map<Long, RemoteError> remoteErrors(List<Map<String, Object>> errors) {
        Map<Long, RemoteError> map = new LinkedHashMap<>();
        if (errors == null) {
            return map;
        }
        for (Map<String, Object> error : errors) {
            Long runProjectId = longOf(error.get("runProjectId"), error.get("run_project_id"));
            if (runProjectId == null) {
                continue;
            }
            String code = firstText(error.get("errorCode"), error.get("error_code"), error.get("code"));
            String message = firstText(error.get("message"), error.get("errorMessage"),
                    error.get("error_message"), error.get("reason"));
            map.put(runProjectId, new RemoteError(code == null ? "REMOTE_REJECTED" : code,
                    message == null ? "上游未给出原因" : message));
        }
        return map;
    }

    private Long longOf(Object... values) {
        for (Object value : values) {
            if (value == null) {
                continue;
            }
            if (value instanceof Number number) {
                return number.longValue();
            }
            try {
                return Long.parseLong(value.toString().trim());
            } catch (NumberFormatException ignored) {
                // 尝试下一个候选字段
            }
        }
        return null;
    }

    private String firstText(Object... values) {
        for (Object value : values) {
            if (value != null && !value.toString().isBlank()) {
                return value.toString().trim();
            }
        }
        return null;
    }

    private BizSyncLog persist(BizSyncLog log, List<ItemTrace> traces, long startMs) {
        LocalDateTime endAt = LocalDateTime.now();
        log.setEndTime(endAt);
        log.setDurationMs(System.currentTimeMillis() - startMs);
        log.setMessage(truncate(log.getMessage()));
        syncLogMapper.insert(log);
        if (traces.isEmpty()) {
            insertTrace(log.getId(), new ItemTrace(null, null, null, null, null, log.getStatus(), log.getMessage()),
                    endAt);
        } else {
            for (ItemTrace trace : traces) {
                insertTrace(log.getId(), trace, endAt);
            }
        }
        return log;
    }

    private BizSyncLog emptyLog(String direction, String bizType, String triggerType, String prefix,
                                Long userId, String message) {
        LocalDateTime now = LocalDateTime.now();
        BizSyncLog log = newLog(direction, bizType, triggerType, prefix + now.format(BATCH_FORMAT), userId, now);
        log.setStatus(BizSyncLog.STATUS_SUCCESS);
        log.setMessage(message);
        return persist(log, List.of(), System.currentTimeMillis());
    }

    private BizSyncLog newLog(String direction, String bizType, String triggerType, String batchNo,
                              Long userId, LocalDateTime startAt) {
        BizSyncLog log = new BizSyncLog();
        log.setDirection(direction);
        log.setBizType(bizType);
        log.setTriggerType(triggerType);
        log.setBatchNo(batchNo);
        log.setStatus(BizSyncLog.STATUS_SUCCESS);
        log.setTotalCount(0);
        log.setSuccessCount(0);
        log.setFailCount(0);
        log.setStartTime(startAt);
        log.setCreateBy(userId);
        log.setCreateTime(startAt);
        return log;
    }

    private ItemTrace candidateTrace(IntegratedProjectAdapter.CandidateMapping mapping, String status, String message) {
        BizProjectCandidate candidate = mapping.candidate();
        String code = candidate == null ? null : candidate.getProjectCode();
        String name = candidate == null ? null : candidate.getProjectName();
        String batch = candidate == null ? null : candidate.getBatch();
        return new ItemTrace(null, code, name, batch, null, status, message);
    }

    private ItemTrace entryTrace(PushEntry entry, String status, String message) {
        BizProject project = entry.project();
        return new ItemTrace(entry.runProject().getProjectId(),
                project == null ? null : project.getProjectCode(),
                project == null ? null : project.getProjectName(),
                project == null ? null : project.getBatch(),
                entry.runProject().getReviewResult(), status, message);
    }

    private void insertTrace(Long logId, ItemTrace trace, LocalDateTime time) {
        BizSyncLogItem item = new BizSyncLogItem();
        item.setLogId(logId);
        item.setProjectId(trace.projectId());
        item.setProjectCode(trace.projectCode());
        item.setProjectName(trace.projectName());
        item.setProjectBatch(trace.projectBatch());
        item.setReviewResult(trace.reviewResult());
        item.setStatus(trace.status());
        item.setMessage(truncate(trace.message()));
        item.setCreateTime(time);
        syncLogItemMapper.insert(item);
    }

    private BizSyncLog selectLatest(String direction) {
        return syncLogMapper.selectOne(new LambdaQueryWrapper<BizSyncLog>()
                .eq(BizSyncLog::getDirection, direction)
                .orderByDesc(BizSyncLog::getCreateTime)
                .last("limit 1"));
    }

    private String cursorValue(String bizType) {
        BizSyncCursor cursor = syncCursorMapper.selectOne(new LambdaQueryWrapper<BizSyncCursor>()
                .eq(BizSyncCursor::getBizType, bizType)
                .last("limit 1"));
        return cursor == null || cursor.getCursorValue() == null || cursor.getCursorValue().isBlank()
                ? null : cursor.getCursorValue();
    }

    private void updateCursor(String bizType, LocalDateTime time) {
        BizSyncCursor cursor = syncCursorMapper.selectOne(new LambdaQueryWrapper<BizSyncCursor>()
                .eq(BizSyncCursor::getBizType, bizType)
                .last("limit 1"));
        if (cursor == null) {
            cursor = new BizSyncCursor();
            cursor.setBizType(bizType);
            cursor.setCursorValue(time.format(CURSOR_FORMAT));
            cursor.setRemark(bizType.equals(BizSyncLog.TYPE_PROJECT) ? "待评审项目抽取水位" : "评审结果回传水位");
            cursor.setUpdateTime(time);
            syncCursorMapper.insert(cursor);
        } else {
            cursor.setCursorValue(time.format(CURSOR_FORMAT));
            cursor.setUpdateTime(time);
            syncCursorMapper.updateById(cursor);
        }
    }

    private SysParam findParam(String key) {
        try {
            return paramMapper.selectOne(new LambdaQueryWrapper<SysParam>()
                    .eq(SysParam::getParamKey, key)
                    .last("limit 1"));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private int paramInt(String key, int fallback) {
        SysParam param = findParam(key);
        if (param == null || param.getParamValue() == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(param.getParamValue().trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private String pullMessage(int total, int success, int fail, LocalDateTime maxUpdated) {
        if (total == 0) {
            return "上游无新增待评审项目，" + (maxUpdated == null ? "水位保持不变" : "水位推进至 " + maxUpdated.format(CURSOR_FORMAT));
        }
        String cursor = maxUpdated == null ? "上游未返回更新时间，水位保持不变"
                : "水位推进至 " + maxUpdated.format(CURSOR_FORMAT);
        return "抽取待评审项目 " + total + " 个，成功 " + success + "，失败 " + fail + "；" + cursor;
    }

    private String pushMessage(int success, int fail, int total) {
        return "回传评审结果 " + total + " 个，成功 " + success + "，失败 " + fail
                + (fail == 0 ? "；失败明细为空" : "；失败明细可在同步日志中查看并重推");
    }

    private String suffix(int total, int fail) {
        return total == 0 ? "" : "；已处理 " + total + " 条，其中失败 " + fail + " 条，水位保留在原处";
    }

    private String statusOf(int success, int fail) {
        if (fail == 0) {
            return BizSyncLog.STATUS_SUCCESS;
        }
        return success == 0 ? BizSyncLog.STATUS_FAILED : BizSyncLog.STATUS_PARTIAL;
    }

    private String reasonOf(RuntimeException e) {
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= MESSAGE_MAX ? value : value.substring(0, MESSAGE_MAX);
    }

    /** 回传项目：轮次项目 + 已关联项目档案，避免逐条重复查询。 */
    private record PushEntry(BizTaskRunProject runProject, BizProject project) {
    }

    private record RemoteError(String code, String message) {
    }

    private record ItemTrace(Long projectId, String projectCode, String projectName, String projectBatch,
                             String reviewResult, String status, String message) {
    }
}
