package cn.com.css.biz.service;

import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.AssignRequest;
import cn.com.css.biz.dto.ReviewerCandidateVO;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizProjectAssignment;
import cn.com.css.biz.entity.BizReviewerRegion;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.mapper.BizProjectAssignmentMapper;
import cn.com.css.biz.mapper.BizProjectFlowLogMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizReviewerRegionMapper;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectMapper;
import cn.com.css.biz.service.impl.AllocServiceImpl;
import cn.com.css.common.exception.BizException;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AllocServiceTest {

    @Mock private BizProjectAssignmentMapper assignmentMapper;
    @Mock private BizProjectFlowLogMapper flowLogMapper;
    @Mock private BizReviewerRegionMapper reviewerRegionMapper;
    @Mock private BizTaskMapper taskMapper;
    @Mock private BizProjectMapper projectMapper;
    @Mock private BizTaskProjectMapper taskProjectMapper;
    @Mock private BizTaskRunProjectMapper runProjectMapper;
    @Mock private RegionService regionService;

    private AllocService service;

    @BeforeEach
    void setUp() {
        initTableInfo(BizProjectAssignment.class);
        initTableInfo(BizReviewerRegion.class);
        initTableInfo(cn.com.css.biz.entity.BizTaskRunProject.class);
        service = new AllocServiceImpl(assignmentMapper, flowLogMapper, reviewerRegionMapper,
                taskMapper, projectMapper, taskProjectMapper, runProjectMapper, regionService);

        LoginUser user = new LoginUser(1L, "admin", "管理员", 3L,
                List.of("SYS_ADMIN"), List.of());
        user.setTenantId(1L);
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(user, null));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("按任务层级、项目区划和审核人授权完成首次分配并写流水")
    void shouldAssignAuthorizedReviewer() {
        mockTaskAndProject("340102");
        when(taskProjectMapper.selectProjectIds(11L)).thenReturn(List.of(100L));
        when(reviewerRegionMapper.selectList(any())).thenReturn(List.of(reviewerRegion("340100", "CITY")));
        when(regionService.ancestorCodes("340102")).thenReturn(List.of("340102", "340100", "340000"));
        when(assignmentMapper.selectOne(any())).thenReturn(null);
        ReviewerCandidateVO candidate = new ReviewerCandidateVO();
        candidate.setUserId(5L);
        candidate.setRealName("王审核");
        when(assignmentMapper.selectCandidates(eq(1L), eq("CITY"), anyList()))
                .thenReturn(List.of(candidate));

        int count = service.assign(request(11L, 100L, 5L), false, "SINGLE");

        assertThat(count).isEqualTo(1);
        verify(assignmentMapper).insert(any(BizProjectAssignment.class));
        verify(flowLogMapper).insert(any(cn.com.css.biz.entity.BizProjectFlowLog.class));
    }

    @Test
    @DisplayName("审核人授权区划不覆盖项目时拒绝分配")
    void shouldRejectUnauthorizedRegion() {
        mockTaskAndProject("340102");
        when(taskProjectMapper.selectProjectIds(11L)).thenReturn(List.of(100L));
        when(reviewerRegionMapper.selectList(any())).thenReturn(List.of(reviewerRegion("340422", "CITY")));
        when(regionService.ancestorCodes("340102")).thenReturn(List.of("340102", "340100", "340000"));

        assertThatThrownBy(() -> service.assign(request(11L, 100L, 5L), false, "SINGLE"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("无权审核");
        verify(assignmentMapper, never()).insert(any(BizProjectAssignment.class));
        verify(flowLogMapper, never()).insert(any(cn.com.css.biz.entity.BizProjectFlowLog.class));
    }

    @Test
    @DisplayName("首次分配接口遇到已有分配时拒绝，提示走改派")
    void shouldRejectDuplicateAssign() {
        mockTaskAndProject("340102");
        when(taskProjectMapper.selectProjectIds(11L)).thenReturn(List.of(100L));
        when(reviewerRegionMapper.selectList(any())).thenReturn(List.of(reviewerRegion("340100", "CITY")));
        when(regionService.ancestorCodes("340102")).thenReturn(List.of("340102", "340100", "340000"));
        BizProjectAssignment existing = new BizProjectAssignment();
        existing.setId(9L);
        existing.setAssigneeId(6L);
        when(assignmentMapper.selectOne(any())).thenReturn(existing);

        assertThatThrownBy(() -> service.assign(request(11L, 100L, 5L), false, "SINGLE"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请使用改派");
    }

    private AssignRequest request(Long taskId, Long projectId, Long assigneeId) {
        AssignRequest.Item item = new AssignRequest.Item();
        item.setTaskId(taskId);
        item.setProjectId(projectId);
        AssignRequest request = new AssignRequest();
        request.setItems(List.of(item));
        request.setAssigneeId(assigneeId);
        request.setAssignType("SINGLE");
        return request;
    }

    private void mockTaskAndProject(String regionCode) {
        BizTask task = new BizTask();
        task.setId(11L);
        task.setName("专项债审核任务");
        task.setConfigJson("{\"auditTier\":\"CITY\"}");
        when(taskMapper.selectById(11L)).thenReturn(task);

        BizProject project = new BizProject();
        project.setId(100L);
        project.setProjectCode("3401002026001");
        project.setProjectName("合肥项目");
        project.setRegionCode(regionCode);
        project.setRegion("瑶海区");
        when(projectMapper.selectById(100L)).thenReturn(project);
    }

    private BizReviewerRegion reviewerRegion(String code, String tier) {
        BizReviewerRegion region = new BizReviewerRegion();
        region.setUserId(5L);
        region.setRegionCode(code);
        region.setReviewerTier(tier);
        return region;
    }

    private void initTableInfo(Class<?> entityClass) {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, entityClass);
    }
}
