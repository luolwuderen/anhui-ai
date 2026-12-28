package cn.com.css.biz.service;

import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.PilotBatchVO;
import cn.com.css.biz.dto.PilotDetailVO;
import cn.com.css.biz.dto.PilotProjectVO;
import cn.com.css.biz.dto.QualitySampleStatsVO;
import cn.com.css.biz.dto.SavePilotBatchRequest;
import cn.com.css.biz.entity.BizPilotBatch;
import cn.com.css.biz.entity.BizPilotProject;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.entity.BizTaskRun;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.mapper.BizIndicatorMapper;
import cn.com.css.biz.mapper.BizPilotBatchMapper;
import cn.com.css.biz.mapper.BizPilotProjectMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizQualitySampleMapper;
import cn.com.css.biz.mapper.BizReportTemplateMapper;
import cn.com.css.biz.mapper.BizRuleMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.mapper.BizTaskRunMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectMapper;
import cn.com.css.biz.service.impl.PilotServiceImpl;
import cn.com.css.common.exception.BizException;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class PilotServiceTest {

    @Mock
    private BizPilotBatchMapper batchMapper;
    @Mock
    private BizPilotProjectMapper pilotProjectMapper;
    @Mock
    private BizQualitySampleMapper sampleMapper;
    @Mock
    private BizTaskProjectMapper taskProjectMapper;
    @Mock
    private BizProjectMapper projectMapper;
    @Mock
    private BizTaskRunMapper runMapper;
    @Mock
    private BizTaskRunProjectMapper runProjectMapper;
    @Mock
    private BizReportTemplateMapper templateMapper;
    @Mock
    private BizRuleMapper ruleMapper;
    @Mock
    private BizIndicatorMapper indicatorMapper;
    @Mock
    private TaskService taskService;
    @Mock
    private TaskRunService taskRunService;

    private PilotService service;

    @BeforeEach
    void setUp() {
        service = new PilotServiceImpl(batchMapper, pilotProjectMapper, sampleMapper, taskProjectMapper,
                projectMapper, runMapper, runProjectMapper, templateMapper, ruleMapper, indicatorMapper,
                taskService, taskRunService, new ObjectMapper());
        LoginUser user = new LoginUser(1L, "admin", "张伟", 3L,
                new ArrayList<>(List.of("SYS_ADMIN")), new ArrayList<>());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("仅待启动批次可启动试点")
    void startRejectsNonDraft() {
        when(batchMapper.selectById(1L)).thenReturn(batch("COMPLETED", null));
        when(taskService.requireAccessible(9L)).thenReturn(task());

        assertThatThrownBy(() -> service.start(1L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("仅待启动批次可启动试点");
    }

    @Test
    @DisplayName("启动试点后回填执行轮次并进入运行中")
    void startExecutesTaskAndMarksRunning() {
        BizPilotBatch batch = batch("DRAFT", null);
        when(batchMapper.selectById(1L)).thenReturn(batch);
        when(taskService.requireAccessible(9L)).thenReturn(task());
        when(taskRunService.execute(9L)).thenReturn(21L);
        when(pilotProjectMapper.selectRowsByBatch(1L)).thenReturn(List.of(pilotProject(11L)));

        PilotBatchVO vo = service.start(1L);

        assertThat(vo.getStatus()).isEqualTo("RUNNING");
        assertThat(vo.getRunId()).isEqualTo(21L);
        verify(batchMapper).updateById(batch);
        verify(taskRunService).execute(9L);
    }

    @Test
    @DisplayName("详情按执行轮次回填指标：均值、P95、吞吐与一致率")
    void detailComputesMetrics() {
        BizPilotBatch batch = batch("RUNNING", 21L);
        when(batchMapper.selectById(1L)).thenReturn(batch);
        when(taskService.requireAccessible(9L)).thenReturn(task());
        BizTaskRun run = new BizTaskRun();
        run.setId(21L);
        run.setTaskId(9L);
        run.setStatus(BizTaskRun.STATUS_COMPLETED);
        run.setStartTime(LocalDateTime.of(2026, 12, 10, 10, 0));
        run.setEndTime(LocalDateTime.of(2026, 12, 10, 10, 4));
        when(runMapper.selectById(21L)).thenReturn(run);
        when(runProjectMapper.selectByRunId(21L)).thenReturn(List.of(
                runProject(101L, 1001L, "PASS", 10, 0, 40),
                runProject(102L, 1002L, "PASS", 10, 1, 50),
                runProject(103L, 1003L, "FAIL", 10, 2, 60),
                runProject(104L, 1004L, "INSUFFICIENT", 10, 3, 70)));
        when(pilotProjectMapper.selectRowsByBatch(1L)).thenReturn(List.of(
                pilotProject(1001L), pilotProject(1002L), pilotProject(1003L), pilotProject(1004L)));
        when(pilotProjectMapper.selectByBatch(1L)).thenReturn(List.of(new PilotProjectVO()));
        when(sampleMapper.selectSampleStats(1L)).thenReturn(sampleStats(10, 9, "90.00"));
        when(sampleMapper.selectRecent(1L, 5)).thenReturn(List.of());

        PilotDetailVO detail = service.detail(1L);

        assertThat(detail.getBatch().getStatus()).isEqualTo("COMPLETED");
        assertThat(detail.getBatch().getPassCount()).isEqualTo(2);
        assertThat(detail.getBatch().getFailCount()).isEqualTo(1);
        assertThat(detail.getBatch().getInsufficientCount()).isEqualTo(1);
        assertThat(detail.getBatch().getAvgDuration()).isEqualByComparingTo("55.0");
        assertThat(detail.getBatch().getP95Duration()).isEqualTo(70);
        assertThat(detail.getBatch().getThroughput()).isEqualByComparingTo("60.00");
        assertThat(detail.getBatch().getConsistencyRate()).isEqualByComparingTo("90.00");
        assertThat(detail.getSampleStats().getRate()).isEqualByComparingTo("90.00");
    }

    @Test
    @DisplayName("创建试点批次校验项目必须属于所选任务")
    void createRejectsProjectOutsideTask() {
        when(taskService.requireAccessible(9L)).thenReturn(task());
        when(taskProjectMapper.selectProjectIds(9L)).thenReturn(List.of(1001L, 1002L));
        SavePilotBatchRequest request = new SavePilotBatchRequest();
        request.setName("试点批次");
        request.setTaskId(9L);
        request.setProjectIds(List.of(1001L, 9999L));

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("存在不属于所选任务的项目");
    }

    @Test
    @DisplayName("创建试点批次生成编号并写入待启动项目")
    void createPersistsBatchAndProjects() {
        when(taskService.requireAccessible(9L)).thenReturn(task());
        when(taskProjectMapper.selectProjectIds(9L)).thenReturn(List.of(1001L, 1002L));
        when(batchMapper.countByNoPrefix(any())).thenReturn(0);
        when(batchMapper.countByNo(any())).thenReturn(0);
        doAnswer(invocation -> {
            BizPilotBatch saved = invocation.getArgument(0);
            saved.setId(88L);
            return 1;
        }).when(batchMapper).insert(any(BizPilotBatch.class));
        when(projectMapper.selectBatchIds(any())).thenReturn(List.of(project(1001L), project(1002L)));

        SavePilotBatchRequest request = new SavePilotBatchRequest();
        request.setName("2026 年第四批次试点");
        request.setTaskId(9L);

        Long id = service.create(request);

        assertThat(id).isEqualTo(88L);
        ArgumentCaptor<BizPilotBatch> batchCaptor = ArgumentCaptor.forClass(BizPilotBatch.class);
        verify(batchMapper).insert(batchCaptor.capture());
        assertThat(batchCaptor.getValue().getBatchNo()).startsWith("PILOT-");
        assertThat(batchCaptor.getValue().getStatus()).isEqualTo("DRAFT");
        assertThat(batchCaptor.getValue().getProjectCount()).isEqualTo(2);
        verify(pilotProjectMapper, org.mockito.Mockito.times(2)).insert(any(BizPilotProject.class));
    }

    @Test
    @DisplayName("导出试点报告包含性能指标与抽检结论章节")
    void reportRendersSections() {
        BizPilotBatch batch = batch("COMPLETED", 21L);
        batch.setAvgDuration(new BigDecimal("45.0"));
        batch.setP95Duration(60);
        when(batchMapper.selectById(1L)).thenReturn(batch);
        when(taskService.requireAccessible(9L)).thenReturn(task());
        when(runMapper.selectById(21L)).thenReturn(null);
        when(pilotProjectMapper.selectByBatch(1L)).thenReturn(List.of(new PilotProjectVO()));
        when(sampleMapper.selectSampleStats(1L)).thenReturn(sampleStats(10, 9, "90.00"));
        when(sampleMapper.selectRecent(1L, 10)).thenReturn(List.of());

        String html = new String(service.report(1L), java.nio.charset.StandardCharsets.UTF_8);

        assertThat(html).contains("专项债券项目 AI 智能审核试点运行报告")
                .contains("二、性能指标")
                .contains("四、结论质量抽检")
                .contains("单项目平均耗时");
    }

    private BizPilotBatch batch(String status, Long runId) {
        BizPilotBatch batch = new BizPilotBatch();
        batch.setId(1L);
        batch.setBatchNo("PILOT-202612-001");
        batch.setName("首批试点运行");
        batch.setTaskId(9L);
        batch.setTaskName("任务");
        batch.setRunId(runId);
        batch.setStatus(status);
        batch.setProjectCount(4);
        batch.setSampleCount(0);
        batch.setConsistentCount(0);
        return batch;
    }

    private BizTask task() {
        BizTask task = new BizTask();
        task.setId(9L);
        task.setName("任务");
        task.setBatch("2026年第4批次");
        task.setPublishStatus(BizTask.STATUS_PUBLISHED);
        task.setDeptId(3L);
        return task;
    }

    private BizPilotProject pilotProject(Long projectId) {
        BizPilotProject row = new BizPilotProject();
        row.setId(projectId);
        row.setBatchId(1L);
        row.setProjectId(projectId);
        row.setStatus("PENDING");
        return row;
    }

    private BizTaskRunProject runProject(Long id, Long projectId, String status, int itemTotal,
                                         int offsetSeconds, int durationSeconds) {
        BizTaskRunProject row = new BizTaskRunProject();
        row.setId(id);
        row.setRunId(21L);
        row.setProjectId(projectId);
        row.setStatus(status);
        row.setItemTotal(itemTotal);
        LocalDateTime start = LocalDateTime.of(2026, 12, 10, 10, 0).plusSeconds(offsetSeconds);
        row.setStartTime(start);
        row.setEndTime(start.plusSeconds(durationSeconds));
        return row;
    }

    private QualitySampleStatsVO sampleStats(int total, int consistent, String rate) {
        QualitySampleStatsVO stats = new QualitySampleStatsVO();
        stats.setTotal(total);
        stats.setDone(total);
        stats.setConsistent(consistent);
        stats.setInconsistent(total - consistent);
        stats.setRate(new BigDecimal(rate));
        return stats;
    }

    private BizProject project(Long id) {
        BizProject project = new BizProject();
        project.setId(id);
        project.setProjectCode("3401002026" + id);
        project.setProjectName("项目" + id);
        project.setUnit("单位");
        project.setProjectType("市政基础设施");
        project.setMaterialCompleteness(100);
        return project;
    }
}
