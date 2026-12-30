package cn.com.css.biz.service;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.SaveTaskRequest;
import cn.com.css.biz.dto.TaskVO;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.entity.BizTaskRun;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.mapper.BizTaskRunMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectMapper;
import cn.com.css.biz.service.impl.TaskServiceImpl;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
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
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

    @Mock
    private BizTaskMapper taskMapper;
    @Mock
    private BizProjectMapper projectMapper;
    @Mock
    private BizTaskProjectMapper taskProjectMapper;
    @Mock
    private BizTaskRunMapper taskRunMapper;
    @Mock
    private BizTaskRunProjectMapper taskRunProjectMapper;
    @Mock
    private cn.com.css.biz.mapper.BizProjectAssignmentMapper assignmentMapper;
    @Mock
    private cn.com.css.biz.mapper.BizProjectFlowLogMapper flowLogMapper;
    @Mock
    private cn.com.css.biz.mapper.BizAuditReportMapper reportMapper;
    @Mock
    private ObjectProvider<TaskWorkflowGateway> workflowGateway;

    private TaskService service;

    @BeforeEach
    void setUp() {
        // 纯 Mockito 单测没有 MyBatis 启动流程，需手动初始化实体的列缓存供 Lambda 条件构造
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                BizTask.class);
        service = new TaskServiceImpl(taskMapper, projectMapper, taskProjectMapper,
                taskRunMapper, taskRunProjectMapper, assignmentMapper, flowLogMapper, reportMapper,
                workflowGateway);
        login(1L, 3L, "BIZ_USER");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("任务列表从配置解析区划，并对比最近一轮计算新增与移出数量")
    void shouldFillRegionAndProjectDelta() {
        TaskVO row = new TaskVO();
        row.setId(9L);
        row.setConfigJson("{\"auditTier\":\"CITY\",\"scope\":{\"region\":\"合肥市\",\"regionCode\":\"340100\"}}");
        when(taskMapper.selectTaskPage(any(), any(), any())).thenAnswer(invocation -> {
            Page<TaskVO> page = invocation.getArgument(0);
            page.setRecords(List.of(row));
            page.setTotal(1);
            return page;
        });

        BizTaskRun latest = new BizTaskRun();
        latest.setId(90L);
        when(taskRunMapper.selectLatest(9L)).thenReturn(latest);
        when(taskProjectMapper.selectProjectIds(9L)).thenReturn(List.of(1L, 3L));
        when(taskRunProjectMapper.selectBaselineProjectIds(9L)).thenReturn(List.of(2L));

        PageResult<TaskVO> result = service.page(new PageQuery(), null, null);

        TaskVO vo = result.getRecords().get(0);
        assertThat(vo.getRegion()).isEqualTo("合肥市");
        assertThat(vo.getRegionCode()).isEqualTo("340100");
        assertThat(vo.getAuditTier()).isEqualTo("CITY");
        assertThat(vo.getAddedCount()).isEqualTo(2);
        assertThat(vo.getRemovedCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("新建任务写入草稿状态并绑定去重后的项目")
    void shouldCreateDraftTaskAndBindProjects() {
        when(projectMapper.selectCount(any(Wrapper.class))).thenReturn(2L);
        doAnswer(invocation -> {
            BizTask task = invocation.getArgument(0);
            task.setId(100L);
            return 1;
        }).when(taskMapper).insert(any(BizTask.class));

        Long id = service.create(request(java.util.Arrays.asList(1L, 2L, 2L, null)));

        assertThat(id).isEqualTo(100L);
        ArgumentCaptor<BizTask> captor = ArgumentCaptor.forClass(BizTask.class);
        verify(taskMapper).insert(captor.capture());
        BizTask saved = captor.getValue();
        assertThat(saved.getName()).isEqualTo("2026 年第 4 批次专项债券审核");
        assertThat(saved.getPublishStatus()).isEqualTo(BizTask.STATUS_DRAFT);
        assertThat(saved.getExecStatus()).isEqualTo("NOT_STARTED");
        assertThat(saved.getProjectCount()).isEqualTo(2);
        assertThat(saved.getDeptId()).isEqualTo(3L);
        assertThat(saved.getCreateBy()).isEqualTo(1L);
        verify(taskProjectMapper).insertBatch(100L, List.of(1L, 2L));
    }

    @Test
    @DisplayName("项目数不一致时拒绝创建任务")
    void shouldRejectCreateWhenProjectInvalid() {
        when(projectMapper.selectCount(any(Wrapper.class))).thenReturn(1L);

        assertThatThrownBy(() -> service.create(request(List.of(1L, 2L))))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("存在无效项目");
        verify(taskMapper, never()).insert(any(BizTask.class));
    }

    @Test
    @DisplayName("新建任务绑定可用执行流程时写入流程 ID")
    void shouldCreateTaskWithRunnableWorkflow() {
        TaskWorkflowGateway gateway = mock(TaskWorkflowGateway.class);
        when(workflowGateway.getIfAvailable()).thenReturn(gateway);
        when(gateway.checkRunnable(9L)).thenReturn(null);
        doAnswer(invocation -> {
            BizTask task = invocation.getArgument(0);
            task.setId(101L);
            return 1;
        }).when(taskMapper).insert(any(BizTask.class));
        SaveTaskRequest request = request(List.of());
        request.setWorkflowId(9L);

        Long id = service.create(request);

        assertThat(id).isEqualTo(101L);
        ArgumentCaptor<BizTask> captor = ArgumentCaptor.forClass(BizTask.class);
        verify(taskMapper).insert(captor.capture());
        assertThat(captor.getValue().getWorkflowId()).isEqualTo(9L);
    }

    @Test
    @DisplayName("绑定不可用执行流程时拒绝保存")
    void shouldRejectCreateWhenWorkflowNotRunnable() {
        TaskWorkflowGateway gateway = mock(TaskWorkflowGateway.class);
        when(workflowGateway.getIfAvailable()).thenReturn(gateway);
        when(gateway.checkRunnable(9L)).thenReturn("执行流程「审核流程」未启用，请先在编排页面启用后再绑定");
        SaveTaskRequest request = request(List.of());
        request.setWorkflowId(9L);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未启用");
        verify(taskMapper, never()).insert(any(BizTask.class));
    }

    @Test
    @DisplayName("编辑任务未指定流程时解除原有绑定")
    void shouldUnbindWorkflowWhenNotProvided() {
        when(taskMapper.selectById(1L)).thenReturn(task(BizTask.STATUS_DRAFT, 0, 3L));

        service.update(1L, request(List.of()));

        verify(taskMapper).update(isNull(), any());
    }

    @Test
    @DisplayName("发布任务校验项目数量并更新发布状态")
    void shouldPublishTaskWhenHasProjects() {
        when(taskMapper.selectById(1L)).thenReturn(task(BizTask.STATUS_DRAFT, 2, 3L));

        service.publish(1L);

        ArgumentCaptor<BizTask> captor = ArgumentCaptor.forClass(BizTask.class);
        verify(taskMapper).updateById(captor.capture());
        assertThat(captor.getValue().getPublishStatus()).isEqualTo(BizTask.STATUS_PUBLISHED);
    }

    @Test
    @DisplayName("项目清单为空也可发布，项目由范围归集或后续补充")
    void shouldPublishTaskWithoutProjects() {
        when(taskMapper.selectById(1L)).thenReturn(task(BizTask.STATUS_DRAFT, 0, 3L));

        service.publish(1L);

        ArgumentCaptor<BizTask> captor = ArgumentCaptor.forClass(BizTask.class);
        verify(taskMapper).updateById(captor.capture());
        assertThat(captor.getValue().getPublishStatus()).isEqualTo(BizTask.STATUS_PUBLISHED);
    }

    @Test
    @DisplayName("重复发布时拒绝发布")
    void shouldRejectPublishWhenAlreadyPublished() {
        when(taskMapper.selectById(2L)).thenReturn(task(BizTask.STATUS_PUBLISHED, 2, 3L));
        assertThatThrownBy(() -> service.publish(2L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已发布");
    }

    @Test
    @DisplayName("停用仅对已发布任务生效")
    void shouldDisableOnlyPublishedTask() {
        when(taskMapper.selectById(1L)).thenReturn(task(BizTask.STATUS_PUBLISHED, 2, 3L));
        service.disable(1L);
        ArgumentCaptor<BizTask> captor = ArgumentCaptor.forClass(BizTask.class);
        verify(taskMapper).updateById(captor.capture());
        assertThat(captor.getValue().getPublishStatus()).isEqualTo(BizTask.STATUS_DISABLED);

        when(taskMapper.selectById(2L)).thenReturn(task(BizTask.STATUS_DRAFT, 2, 3L));
        assertThatThrownBy(() -> service.disable(2L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("仅已发布任务可停用");
    }

    @Test
    @DisplayName("编辑任务重建项目绑定，已发布任务不可编辑")
    void shouldUpdateDraftAndRejectPublished() {
        when(taskMapper.selectById(1L)).thenReturn(task(BizTask.STATUS_DRAFT, 2, 3L));
        when(projectMapper.selectCount(any(Wrapper.class))).thenReturn(1L);

        service.update(1L, request(List.of(2L)));

        verify(taskProjectMapper).deleteByTaskId(1L);
        verify(taskProjectMapper).insertBatch(1L, List.of(2L));

        when(taskMapper.selectById(2L)).thenReturn(task(BizTask.STATUS_PUBLISHED, 2, 3L));
        assertThatThrownBy(() -> service.update(2L, request(List.of(2L))))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("仅草稿或已停用任务可编辑");
    }

    @Test
    @DisplayName("无历史任务可删除并清理项目关联，已发布任务需先停用")
    void shouldDeleteTaskWithoutHistoryAndRejectPublished() {
        when(taskMapper.selectById(1L)).thenReturn(task(BizTask.STATUS_DRAFT, 2, 3L));
        service.delete(1L);
        verify(taskProjectMapper).deleteByTaskId(1L);
        verify(taskMapper).deleteById(1L);
        verify(assignmentMapper, never()).delete(any());
        verify(flowLogMapper, never()).delete(any());

        when(taskMapper.selectById(2L)).thenReturn(task(BizTask.STATUS_PUBLISHED, 2, 3L));
        assertThatThrownBy(() -> service.delete(2L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("先停用");
        verify(taskMapper, never()).deleteById(2L);
    }

    @Test
    @DisplayName("存在执行历史的任务禁止删除并保留分配流转记录")
    void shouldRejectDeleteWhenExecutionHistoryExists() {
        when(taskMapper.selectById(1L)).thenReturn(task(BizTask.STATUS_DISABLED, 2, 3L));
        when(taskRunMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("执行记录")
                .hasMessageContaining("不能删除");

        verify(taskProjectMapper, never()).deleteByTaskId(any());
        verify(taskMapper, never()).deleteById(anyLong());
        verify(assignmentMapper, never()).delete(any());
        verify(flowLogMapper, never()).delete(any());
    }

    @Test
    @DisplayName("存在复核结论、报告或分配流转记录时均禁止删除")
    void shouldRejectDeleteWhenReviewReportOrFlowHistoryExists() {
        when(taskMapper.selectById(1L)).thenReturn(task(BizTask.STATUS_DISABLED, 2, 3L));

        when(taskRunProjectMapper.selectCount(any())).thenReturn(1L);
        assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("执行、复核");
        verify(taskMapper, never()).deleteById(anyLong());

        when(taskRunProjectMapper.selectCount(any())).thenReturn(0L);
        when(reportMapper.selectCount(any())).thenReturn(1L);
        assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("报告记录");
        verify(taskMapper, never()).deleteById(anyLong());

        when(reportMapper.selectCount(any())).thenReturn(0L);
        when(flowLogMapper.selectCount(any())).thenReturn(1L);
        assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("项目分配与流转记录");
        verify(taskMapper, never()).deleteById(anyLong());
        verify(flowLogMapper, never()).delete(any());
    }

    @Test
    @DisplayName("任务数据权限：跨部门不可访问，系统管理员可访问")
    void shouldCheckTaskDataScope() {
        when(taskMapper.selectById(1L)).thenReturn(task(BizTask.STATUS_DRAFT, 2, 9L));
        assertThatThrownBy(() -> service.requireAccessible(1L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("无权操作");

        login(1L, 3L, "SYS_ADMIN");
        assertThat(service.requireAccessible(1L).getId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("任务不存在时提示")
    void shouldRejectMissingTask() {
        when(taskMapper.selectById(any())).thenReturn(null);
        assertThatThrownBy(() -> service.requireAccessible(99L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("任务不存在");
    }

    private void login(Long userId, Long deptId, String role) {
        LoginUser user = new LoginUser(userId, "admin", "张伟", deptId,
                new ArrayList<>(List.of(role)), new ArrayList<>());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
        assertThat(CurrentUserHolder.get().getUserId()).isEqualTo(userId);
    }

    private BizTask task(String publishStatus, int projectCount, Long deptId) {
        BizTask task = new BizTask();
        task.setId(1L);
        task.setPublishStatus(publishStatus);
        task.setProjectCount(projectCount);
        task.setDeptId(deptId);
        return task;
    }

    private SaveTaskRequest request(List<Long> projectIds) {
        SaveTaskRequest request = new SaveTaskRequest();
        request.setName(" 2026 年第 4 批次专项债券审核 ");
        request.setBatch("发行申报·2026年第4批次");
        request.setExecMode("MANUAL");
        request.setProjectIds(projectIds);
        request.setRemark("演示");
        return request;
    }
}
