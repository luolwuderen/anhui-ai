package cn.com.css.biz.service;

import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.FlowActionRequest;
import cn.com.css.biz.dto.ReviewFlowResultVO;
import cn.com.css.biz.entity.BizProjectAssignment;
import cn.com.css.biz.entity.BizProjectFlowLog;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.mapper.BizProjectAssignmentMapper;
import cn.com.css.biz.mapper.BizProjectFlowLogMapper;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectMapper;
import cn.com.css.biz.service.impl.AllocFlowServiceImpl;
import cn.com.css.common.exception.BizException;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AllocFlowServiceTest {

    @Mock private BizProjectAssignmentMapper assignmentMapper;
    @Mock private BizProjectFlowLogMapper flowLogMapper;
    @Mock private BizTaskRunProjectMapper runProjectMapper;
    @Mock private BizTaskProjectMapper taskProjectMapper;
    @Mock private BizTaskMapper taskMapper;

    private AllocFlowService service;

    @BeforeEach
    void setUp() {
        initTableInfo(BizProjectAssignment.class);
        initTableInfo(BizProjectFlowLog.class);
        initTableInfo(BizTaskRunProject.class);
        service = new AllocFlowServiceImpl(assignmentMapper, flowLogMapper, runProjectMapper,
                taskProjectMapper, taskMapper);
        lenient().when(assignmentMapper.update(isNull(), any())).thenReturn(1);

        LoginUser user = new LoginUser(1L, "admin", "管理员", 3L, List.of("SYS_ADMIN"), List.of());
        user.setTenantId(1L);
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(user, null));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("市级复核通过后写上报省厅流水并推进状态")
    void shouldReportCityReviewToProvince() {
        BizProjectAssignment assignment = assignment("CITY");
        BizTaskRunProject runProject = runProject(55L, "PASS");
        when(assignmentMapper.selectOne(any())).thenReturn(assignment);

        ReviewFlowResultVO result = service.onReviewCompleted(runProject, "PASS", "同意", currentUser());

        assertThat(result).isNotNull();
        assertThat(result.getAction()).isEqualTo(BizProjectFlowLog.ACTION_REPORT_PROVINCE);
        assertThat(result.getFlowStatus()).isEqualTo("PROVINCE_REPORTED");
        assertThat(result.getFromTier()).isEqualTo("CITY");
        assertThat(result.getToTier()).isEqualTo("PROVINCE");
        verify(assignmentMapper).update(isNull(), any());

        BizProjectFlowLog log = captureLog();
        assertThat(log.getAction()).isEqualTo("REPORT_PROVINCE");
        assertThat(log.getFromTier()).isEqualTo("CITY");
        assertThat(log.getToTier()).isEqualTo("PROVINCE");
        assertThat(log.getComment()).isEqualTo("同意");
    }

    @Test
    @DisplayName("省级依据不足结论退回地市并要求原因")
    void shouldReturnProvinceInsufficientToCity() {
        BizProjectAssignment assignment = assignment("PROVINCE");
        BizTaskRunProject runProject = runProject(56L, "INSUFFICIENT");
        when(assignmentMapper.selectOne(any())).thenReturn(assignment);

        ReviewFlowResultVO result = service.onReviewCompleted(
                runProject, "INSUFFICIENT", "收益依据不足", currentUser());

        assertThat(result.getAction()).isEqualTo(BizProjectFlowLog.ACTION_RETURN_CITY);
        assertThat(result.getFlowStatus()).isEqualTo("RETURNED");
        assertThat(result.getReturnTarget()).isEqualTo("CITY");
        BizProjectFlowLog log = captureLog();
        assertThat(log.getToTier()).isEqualTo("CITY");
    }

    @Test
    @DisplayName("省级复核通过前必须存在市级上报记录")
    void shouldRejectProvinceCompleteWithoutReport() {
        BizProjectAssignment assignment = assignment("PROVINCE");
        BizTaskRunProject runProject = runProject(57L, "PASS");
        when(assignmentMapper.selectOne(any())).thenReturn(assignment);
        when(flowLogMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service.onReviewCompleted(runProject, "PASS", "同意", currentUser()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("尚未上报省厅");
        verify(assignmentMapper, never()).update(isNull(), any());
        verify(flowLogMapper, never()).insert(any(BizProjectFlowLog.class));
    }

    @Test
    @DisplayName("市级上报后且未被退回时省级复核通过并完成")
    void shouldCompleteProvinceAfterReport() {
        BizProjectAssignment assignment = assignment("PROVINCE");
        BizTaskRunProject runProject = runProject(57L, "PASS");
        BizProjectFlowLog reportLog = new BizProjectFlowLog();
        reportLog.setId(100L);
        reportLog.setAction(BizProjectFlowLog.ACTION_REPORT_PROVINCE);
        when(assignmentMapper.selectOne(any())).thenReturn(assignment);
        when(flowLogMapper.selectOne(any())).thenReturn(reportLog, null);

        ReviewFlowResultVO result = service.onReviewCompleted(
                runProject, "PASS", "同意", currentUser());

        assertThat(result.getAction()).isEqualTo(BizProjectFlowLog.ACTION_REVIEW_COMPLETE);
        assertThat(result.getFlowStatus()).isEqualTo(BizProjectAssignment.FLOW_REVIEW_DONE);
        verify(assignmentMapper).update(isNull(), any());
        verify(flowLogMapper).insert(any(BizProjectFlowLog.class));
    }

    @Test
    @DisplayName("最近一次市级退回晚于上报记录时禁止直接完成省级审核")
    void shouldRejectProvinceCompleteWhenReturnedAfterReport() {
        BizProjectAssignment assignment = assignment("PROVINCE");
        BizTaskRunProject runProject = runProject(57L, "PASS");
        BizProjectFlowLog reportLog = new BizProjectFlowLog();
        reportLog.setId(100L);
        reportLog.setAction(BizProjectFlowLog.ACTION_REPORT_PROVINCE);
        BizProjectFlowLog returnLog = new BizProjectFlowLog();
        returnLog.setId(101L);
        returnLog.setAction(BizProjectFlowLog.ACTION_RETURN_CITY);
        when(assignmentMapper.selectOne(any())).thenReturn(assignment);
        when(flowLogMapper.selectOne(any())).thenReturn(reportLog, returnLog);

        assertThatThrownBy(() -> service.onReviewCompleted(runProject, "PASS", "同意", currentUser()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("需地市重新复核并上报");
        verify(assignmentMapper, never()).update(isNull(), any());
    }

    @Test
    @DisplayName("同一轮次已处于目标状态时幂等返回且不重复写流水")
    void shouldIdempotentWhenSameTransitionAlreadyApplied() {
        BizProjectAssignment assignment = assignment("CITY");
        assignment.setFlowStatus(BizProjectAssignment.FLOW_PROVINCE_REPORTED);
        assignment.setFlowRunProjectId(55L);
        BizTaskRunProject runProject = runProject(55L, "PASS");
        when(assignmentMapper.selectOne(any())).thenReturn(assignment);

        ReviewFlowResultVO result = service.onReviewCompleted(
                runProject, "PASS", "同意", currentUser());

        assertThat(result.getFlowStatus()).isEqualTo(BizProjectAssignment.FLOW_PROVINCE_REPORTED);
        verify(assignmentMapper, never()).update(isNull(), any());
        verify(flowLogMapper, never()).insert(any(BizProjectFlowLog.class));
    }

    @Test
    @DisplayName("CAS更新0行时拒绝并避免写入流转流水")
    void shouldRejectWhenFlowStateChangedConcurrently() {
        BizProjectAssignment assignment = assignment("CITY");
        BizTaskRunProject runProject = runProject(58L, "PASS");
        when(assignmentMapper.selectOne(any())).thenReturn(assignment);
        when(assignmentMapper.update(isNull(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.onReviewCompleted(runProject, "PASS", "同意", currentUser()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("流转状态已变更");
        verify(flowLogMapper, never()).insert(any(BizProjectFlowLog.class));
    }

    @Test
    @DisplayName("手动退回接口缺少原因时拒绝")
    void shouldRejectManualReturnWithoutReason() {
        FlowActionRequest request = new FlowActionRequest();
        request.setTaskId(21L);
        request.setProjectId(15L);

        assertThatThrownBy(() -> service.returnProject(request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("必须填写退回原因");
    }

    @Test
    @DisplayName("手动上报要求项目仍在任务清单且复核通过")
    void shouldReportManuallyAfterReviewDone() {
        FlowActionRequest request = new FlowActionRequest();
        request.setTaskId(21L);
        request.setProjectId(15L);
        when(taskProjectMapper.selectProjectIds(21L)).thenReturn(List.of(15L));
        when(assignmentMapper.selectOne(any())).thenReturn(assignment("CITY"));
        when(runProjectMapper.selectOne(any())).thenReturn(runProject(55L, "PASS"));

        ReviewFlowResultVO result = service.reportToProvince(request);

        assertThat(result.getAction()).isEqualTo("REPORT_PROVINCE");
        verify(flowLogMapper).insert(any(BizProjectFlowLog.class));
    }

    private BizProjectAssignment assignment(String tier) {
        BizProjectAssignment assignment = new BizProjectAssignment();
        assignment.setId(9L);
        assignment.setTaskId(21L);
        assignment.setProjectId(15L);
        assignment.setAuditTier(tier);
        assignment.setAssigneeId(7L);
        assignment.setAssigneeName("王审核");
        assignment.setRegionCode("340102");
        assignment.setRegionName("瑶海区");
        return assignment;
    }

    private BizTaskRunProject runProject(Long id, String result) {
        BizTaskRunProject runProject = new BizTaskRunProject();
        runProject.setId(id);
        runProject.setTaskId(21L);
        runProject.setProjectId(15L);
        runProject.setReviewStatus(BizTaskRunProject.REVIEW_DONE);
        runProject.setReviewResult(result);
        return runProject;
    }

    private LoginUser currentUser() {
        return (LoginUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }

    private BizProjectFlowLog captureLog() {
        ArgumentCaptor<BizProjectFlowLog> captor = ArgumentCaptor.forClass(BizProjectFlowLog.class);
        verify(flowLogMapper).insert(captor.capture());
        return captor.getValue();
    }

    private void initTableInfo(Class<?> entityClass) {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, entityClass);
    }
}
