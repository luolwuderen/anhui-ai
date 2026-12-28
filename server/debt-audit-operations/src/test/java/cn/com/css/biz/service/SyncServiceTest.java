package cn.com.css.biz.service;

import cn.com.css.biz.dto.SyncOverviewVO;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizProjectCandidate;
import cn.com.css.biz.event.ProjectDataReadyEvent;
import cn.com.css.biz.entity.BizSyncCursor;
import cn.com.css.biz.entity.BizSyncLog;
import cn.com.css.biz.entity.BizSyncLogItem;
import cn.com.css.biz.entity.BizSyncResult;
import cn.com.css.biz.entity.BizSyncResultError;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.integration.IntegratedDebtClient;
import cn.com.css.biz.integration.IntegratedProjectAdapter;
import cn.com.css.biz.integration.IntegrationConfig;
import cn.com.css.biz.integration.IntegrationConfigProvider;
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
import cn.com.css.biz.service.impl.SyncServiceImpl;
import cn.com.css.system.mapper.SysParamMapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ExtendWith(MockitoExtension.class)
class SyncServiceTest {

    @Mock
    private BizSyncLogMapper syncLogMapper;
    @Mock
    private BizSyncCursorMapper syncCursorMapper;
    @Mock
    private BizSyncResultMapper syncResultMapper;
    @Mock
    private BizProjectCandidateMapper candidateMapper;
    @Mock
    private BizTaskRunProjectMapper runProjectMapper;
    @Mock
    private BizSyncLogItemMapper syncLogItemMapper;
    @Mock
    private BizProjectMapper projectMapper;
    @Mock
    private BizSyncResultErrorMapper resultErrorMapper;
    @Mock
    private SysParamMapper paramMapper;
    @Mock
    private IntegratedDebtClient client;
    @Mock
    private IntegrationConfigProvider configProvider;
    @Mock
    private org.springframework.context.ApplicationEventPublisher eventPublisher;

    private SyncService service;

    @BeforeEach
    void setUp() {
        service = new SyncServiceImpl(syncLogMapper, syncCursorMapper, syncResultMapper, candidateMapper,
                runProjectMapper, syncLogItemMapper, projectMapper, resultErrorMapper, paramMapper,
                client, new IntegratedProjectAdapter(), configProvider, eventPublisher);
    }

    @Test
    @DisplayName("对接概览返回水位、待抽取、待回传与待重推数量及最近日志")
    void shouldReturnOverview() {
        BizSyncCursor cursor = new BizSyncCursor();
        cursor.setBizType(BizSyncLog.TYPE_PROJECT);
        cursor.setCursorValue("2026-11-12 16:30:00");
        when(syncCursorMapper.selectList(any(Wrapper.class))).thenReturn(List.of(cursor));
        when(candidateMapper.selectCount(any(Wrapper.class))).thenReturn(3L);
        when(runProjectMapper.selectCount(any(Wrapper.class))).thenReturn(2L);
        when(resultErrorMapper.countRetryable()).thenReturn(1L);
        BizSyncLog inbound = log(BizSyncLog.DIRECTION_IN);
        BizSyncLog outbound = log(BizSyncLog.DIRECTION_OUT);
        when(syncLogMapper.selectOne(any(Wrapper.class))).thenReturn(inbound, outbound);

        SyncOverviewVO overview = service.overview();

        assertThat(overview.getCursors()).hasSize(1);
        assertThat(overview.getPendingProjects()).isEqualTo(3);
        assertThat(overview.getPendingResults()).isEqualTo(2);
        assertThat(overview.getRetryableResults()).isEqualTo(1);
        assertThat(overview.getLastInbound().getDirection()).isEqualTo(BizSyncLog.DIRECTION_IN);
        assertThat(overview.getLastOutbound().getDirection()).isEqualTo(BizSyncLog.DIRECTION_OUT);
    }

    @Test
    @DisplayName("抽取按水位分页拉取、按项目编码写入候选池并推进到最大更新时间")
    void shouldPullByCursorAndAdvanceWatermark() {
        when(client.isConfigured()).thenReturn(true);
        when(configProvider.current()).thenReturn(config(true, 50));
        when(paramMapper.selectOne(any(Wrapper.class))).thenReturn(null);
        BizSyncCursor cursor = new BizSyncCursor();
        cursor.setId(1L);
        cursor.setBizType(BizSyncLog.TYPE_PROJECT);
        cursor.setCursorValue("2026-12-01 00:00:00");
        when(syncCursorMapper.selectOne(any(Wrapper.class))).thenReturn(cursor);
        when(client.fetchPendingProjects(eq("2026-12-01 00:00:00"), eq(1), anyInt())).thenReturn(new IntegrationPage(
                List.of(candidate("P-1", "2026-12-02 09:00:00"), candidate("P-2", "2026-12-02 10:00:00")),
                3, true, "req-1"));
        when(client.fetchPendingProjects(eq("2026-12-01 00:00:00"), eq(2), anyInt())).thenReturn(new IntegrationPage(
                List.of(candidate("P-3", "2026-12-02 09:30:00")), 3, false, "req-2"));
        when(candidateMapper.selectOne(any(Wrapper.class))).thenReturn(null);

        BizSyncLog log = service.pull(1L);

        assertThat(log.getDirection()).isEqualTo(BizSyncLog.DIRECTION_IN);
        assertThat(log.getStatus()).isEqualTo(BizSyncLog.STATUS_SUCCESS);
        assertThat(log.getTotalCount()).isEqualTo(3);
        assertThat(log.getSuccessCount()).isEqualTo(3);
        assertThat(log.getFailCount()).isZero();
        assertThat(log.getTriggerType()).isEqualTo(BizSyncLog.TRIGGER_MANUAL);
        assertThat(log.getBatchNo()).startsWith("IN-");
        assertThat(log.getRequestId()).isEqualTo("req-2");
        assertThat(log.getDurationMs()).isNotNull();
        verify(candidateMapper, times(3)).insert(any(BizProjectCandidate.class));
        assertThat(cursor.getCursorValue()).isEqualTo("2026-12-02 10:00:00");
        verify(syncCursorMapper).updateById(cursor);
        verify(syncLogItemMapper, times(3)).insert(any(BizSyncLogItem.class));

        ArgumentCaptor<ProjectDataReadyEvent> eventCaptor =
                ArgumentCaptor.forClass(ProjectDataReadyEvent.class);
        verify(eventPublisher, times(1)).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().eventType()).isEqualTo(ProjectDataReadyEvent.BATCH_READY);
    }

    @Test
    @DisplayName("未启用对接时抽取返回明确失败原因且不动水位、不写候选池")
    void shouldFailPullWhenNotConfigured() {
        when(client.isConfigured()).thenReturn(false);

        BizSyncLog log = service.pull(1L);

        assertThat(log.getStatus()).isEqualTo(BizSyncLog.STATUS_FAILED);
        assertThat(log.getErrorCode()).isEqualTo("NOT_CONFIGURED");
        assertThat(log.getMessage()).contains("未启用");
        verify(candidateMapper, never()).insert(any(BizProjectCandidate.class));
        verify(syncCursorMapper, never()).updateById(any(BizSyncCursor.class));
        verify(syncCursorMapper, never()).insert(any(BizSyncCursor.class));
        verify(syncLogMapper).insert(log);
    }

    @Test
    @DisplayName("脏数据如实计失败，不写入候选池")
    void shouldSkipInvalidCandidate() {
        when(client.isConfigured()).thenReturn(true);
        when(configProvider.current()).thenReturn(config(true, 50));
        when(paramMapper.selectOne(any(Wrapper.class))).thenReturn(null);
        when(syncCursorMapper.selectOne(any(Wrapper.class))).thenReturn(null);
        Map<String, Object> bad = new LinkedHashMap<>();
        bad.put("projectName", "缺少编码的项目");
        when(client.fetchPendingProjects(any(), eq(1), anyInt())).thenReturn(
                new IntegrationPage(List.of(candidate("P-1", "2026-12-02 09:00:00"), bad), 2, false, "req-3"));
        when(candidateMapper.selectOne(any(Wrapper.class))).thenReturn(null);

        BizSyncLog log = service.pull(1L);

        assertThat(log.getStatus()).isEqualTo(BizSyncLog.STATUS_PARTIAL);
        assertThat(log.getSuccessCount()).isEqualTo(1);
        assertThat(log.getFailCount()).isEqualTo(1);
        verify(candidateMapper, times(1)).insert(any(BizProjectCandidate.class));
        verify(syncLogItemMapper, times(2)).insert(any(BizSyncLogItem.class));
    }

    @Test
    @DisplayName("回传按上游受理数与失败明细落库，失败项不写成功记录")
    void shouldPushPartiallyAndRecordErrors() {
        when(client.isConfigured()).thenReturn(true);
        when(configProvider.current()).thenReturn(config(true, 50));
        BizTaskRunProject first = runProject(11L, 1L, BizTaskRunProject.RESULT_PASS);
        BizTaskRunProject second = runProject(12L, 2L, BizTaskRunProject.RESULT_FAIL);
        when(runProjectMapper.selectList(any(Wrapper.class))).thenReturn(List.of(first, second));
        when(projectMapper.selectById(1L)).thenReturn(project("P-1"));
        when(projectMapper.selectById(2L)).thenReturn(project("P-2"));
        when(resultErrorMapper.selectCount(any(Wrapper.class))).thenReturn(0L);
        when(client.pushResults(any())).thenReturn(new IntegrationPushAck(true, 1, 1, "R-1", "部分受理",
                List.of(Map.of("runProjectId", 12L, "errorCode", "E-01", "message", "材料不全")), "req-4"));
        when(syncCursorMapper.selectOne(any(Wrapper.class))).thenReturn(null);

        BizSyncLog log = service.push(2L);

        assertThat(log.getDirection()).isEqualTo(BizSyncLog.DIRECTION_OUT);
        assertThat(log.getStatus()).isEqualTo(BizSyncLog.STATUS_PARTIAL);
        assertThat(log.getTotalCount()).isEqualTo(2);
        assertThat(log.getSuccessCount()).isEqualTo(1);
        assertThat(log.getFailCount()).isEqualTo(1);
        assertThat(log.getRequestId()).isEqualTo("req-4");
        verify(syncResultMapper, times(1)).insert(any(BizSyncResult.class));
        verify(resultErrorMapper, times(1)).insert(any(BizSyncResultError.class));
        verify(syncLogItemMapper, times(2)).insert(any(BizSyncLogItem.class));
        verify(syncCursorMapper).insert(any(BizSyncCursor.class));
    }

    @Test
    @DisplayName("仅重推失败明细：无失败记录时直接返回，不外呼")
    void shouldSkipRetryWhenNoErrorDetail() {
        when(resultErrorMapper.selectRetryableRunProjectIds(anyInt())).thenReturn(List.of());

        BizSyncLog log = service.retryPush(3L);

        assertThat(log.getTriggerType()).isEqualTo(BizSyncLog.TRIGGER_RETRY);
        assertThat(log.getMessage()).contains("无待重推");
        verify(client, never()).pushResults(any());
        verify(syncLogMapper).insert(log);
    }

    @Test
    @DisplayName("重推失败明细成功后写成功回传记录")
    void shouldRetryFailedDetail() {
        when(resultErrorMapper.selectRetryableRunProjectIds(anyInt())).thenReturn(List.of(12L));
        BizTaskRunProject failed = runProject(12L, 2L, BizTaskRunProject.RESULT_FAIL);
        when(runProjectMapper.selectBatchIds(any())).thenReturn(List.of(failed));
        when(projectMapper.selectById(2L)).thenReturn(project("P-2"));
        when(client.isConfigured()).thenReturn(true);
        when(configProvider.current()).thenReturn(config(true, 50));
        when(resultErrorMapper.selectCount(any(Wrapper.class))).thenReturn(1L);
        when(client.pushResults(any())).thenReturn(new IntegrationPushAck(true, 1, 0, "R-2", "受理成功",
                List.of(), "req-5"));
        when(syncCursorMapper.selectOne(any(Wrapper.class))).thenReturn(null);

        BizSyncLog log = service.retryPush(3L);

        assertThat(log.getTriggerType()).isEqualTo(BizSyncLog.TRIGGER_RETRY);
        assertThat(log.getBatchNo()).startsWith("OUT-RETRY-");
        assertThat(log.getStatus()).isEqualTo(BizSyncLog.STATUS_SUCCESS);
        assertThat(log.getSuccessCount()).isEqualTo(1);
        verify(syncResultMapper).insert(any(BizSyncResult.class));
        verify(resultErrorMapper, never()).insert(any(BizSyncResultError.class));
    }

    private IntegrationConfig config(boolean enabled, int batchSize) {
        return new IntegrationConfig("http://127.0.0.1:1", IntegrationConfig.AUTH_NONE, "", "",
                3000, batchSize, enabled);
    }

    private Map<String, Object> candidate(String code, String updatedAt) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("projectCode", code);
        map.put("projectName", "项目" + code);
        map.put("updatedAt", updatedAt);
        return map;
    }

    private BizTaskRunProject runProject(Long id, Long projectId, String result) {
        BizTaskRunProject item = new BizTaskRunProject();
        item.setId(id);
        item.setProjectId(projectId);
        item.setReviewStatus(BizTaskRunProject.REVIEW_DONE);
        item.setReviewResult(result);
        item.setReviewTime(LocalDateTime.of(2026, 12, 16, 10, 0));
        return item;
    }

    private BizProject project(String code) {
        BizProject project = new BizProject();
        project.setProjectCode(code);
        project.setProjectName("项目" + code);
        project.setBatch("2026 年第三批次");
        return project;
    }

    private BizSyncLog log(String direction) {
        BizSyncLog log = new BizSyncLog();
        log.setDirection(direction);
        return log;
    }
}
