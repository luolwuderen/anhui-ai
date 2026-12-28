package cn.com.css.biz.service;

import cn.com.css.biz.dto.ProjectArchiveVO;
import cn.com.css.biz.dto.ProjectDeleteResultVO;
import cn.com.css.biz.dto.ProjectImportRequest;
import cn.com.css.biz.dto.ProjectImportResultVO;
import cn.com.css.biz.dto.ProjectImportRow;
import cn.com.css.biz.event.ProjectDataReadyEvent;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizProjectApproval;
import cn.com.css.biz.entity.BizProjectArchive;
import cn.com.css.biz.mapper.BizProjectApprovalMapper;
import cn.com.css.biz.mapper.BizProjectArchiveMapper;
import cn.com.css.biz.mapper.BizProjectCandidateMapper;
import cn.com.css.biz.mapper.BizProjectDeclareMapper;
import cn.com.css.biz.mapper.BizProjectFileMapper;
import cn.com.css.biz.mapper.BizProjectIncomeMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizProjectRecordMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.service.impl.ProjectServiceImpl;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class ProjectServiceArchiveImportTest {

    @Mock
    private BizProjectMapper projectMapper;
    @Mock
    private BizProjectCandidateMapper candidateMapper;
    @Mock
    private BizProjectArchiveMapper archiveMapper;
    @Mock
    private BizProjectApprovalMapper approvalMapper;
    @Mock
    private BizProjectIncomeMapper incomeMapper;
    @Mock
    private BizProjectDeclareMapper declareMapper;
    @Mock
    private BizProjectRecordMapper recordMapper;
    @Mock
    private BizProjectFileMapper fileMapper;
    @Mock
    private BizTaskProjectMapper taskProjectMapper;
    @Mock
    private ProjectExcelParser excelParser;
    @Mock
    private RegionService regionService;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private ProjectService service;

    @BeforeEach
    void setUp() {
        service = new ProjectServiceImpl(projectMapper, candidateMapper, archiveMapper, approvalMapper, incomeMapper,
                declareMapper, recordMapper, fileMapper, taskProjectMapper, excelParser, regionService,
                eventPublisher);
    }

    @Test
    @DisplayName("一户式：没有档案数据时仍返回基本信息与空分区")
    void shouldReturnBasicArchiveWhenArchiveMissing() {
        BizProject project = new BizProject();
        project.setId(1L);
        project.setProjectName("城东产业园区基础设施建设项目");
        project.setProjectCode("3401002026001");
        project.setStatus(1);
        when(projectMapper.selectById(1L)).thenReturn(project);
        when(archiveMapper.selectById(1L)).thenReturn(null);
        when(approvalMapper.selectList(any(Wrapper.class))).thenReturn(List.of());
        when(incomeMapper.selectList(any(Wrapper.class))).thenReturn(List.of());
        when(declareMapper.selectList(any(Wrapper.class))).thenReturn(List.of());
        when(recordMapper.selectList(any(Wrapper.class))).thenReturn(List.of());
        when(fileMapper.selectList(any(Wrapper.class))).thenReturn(List.of());

        ProjectArchiveVO vo = service.archive(1L);

        assertThat(vo.getProjectName()).isEqualTo("城东产业园区基础设施建设项目");
        assertThat(vo.getApprovals()).isEmpty();
        assertThat(vo.getFiles()).isEmpty();
    }

    @Test
    @DisplayName("一户式：返回基本档案与手续清单")
    void shouldReturnArchiveWithDetails() {
        BizProject project = new BizProject();
        project.setId(1L);
        project.setProjectName("城东产业园区基础设施建设项目");
        project.setStatus(1);
        when(projectMapper.selectById(1L)).thenReturn(project);

        BizProjectArchive archive = new BizProjectArchive();
        archive.setProjectId(1L);
        archive.setDept("市发展和改革委员会");
        archive.setInvestAmount(new BigDecimal("45300"));
        when(archiveMapper.selectById(1L)).thenReturn(archive);
        BizProjectApproval approval = new BizProjectApproval();
        approval.setItemName("项目立项批复");
        when(approvalMapper.selectList(any(Wrapper.class))).thenReturn(List.of(approval));
        when(incomeMapper.selectList(any(Wrapper.class))).thenReturn(List.of());
        when(declareMapper.selectList(any(Wrapper.class))).thenReturn(List.of());
        when(recordMapper.selectList(any(Wrapper.class))).thenReturn(List.of());
        when(fileMapper.selectList(any(Wrapper.class))).thenReturn(List.of());

        ProjectArchiveVO vo = service.archive(1L);

        assertThat(vo.getDept()).isEqualTo("市发展和改革委员会");
        assertThat(vo.getInvestAmount()).isEqualByComparingTo("45300");
        assertThat(vo.getApprovals()).singleElement()
                .satisfies(item -> assertThat(item.getItemName()).isEqualTo("项目立项批复"));
    }

    @Test
    @DisplayName("一户式：项目不存在时提示业务异常")
    void shouldRejectArchiveForMissingProject() {
        when(projectMapper.selectById(anyLong())).thenReturn(null);

        assertThatThrownBy(() -> service.archive(9L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("项目不存在");
    }

    @Test
    @DisplayName("导入项目：跳过重复编码与校验未通过的行")
    void shouldSkipDuplicateAndInvalidRows() {
        ProjectImportRow fresh = row("3401002026009", "片区路网改造工程", true);
        fresh.setBondTerm("20");
        ProjectImportRow duplicate = row("3401002026001", "已存在项目", true);
        ProjectImportRow invalid = row("3401002026012", "缺金额项目", false);
        invalid.setReason("缺少必填列：申请金额");
        when(projectMapper.selectCount(any(Wrapper.class))).thenReturn(0L, 1L);
        when(candidateMapper.selectOne(any(Wrapper.class))).thenReturn(null);
        doAnswer(invocation -> {
            ((BizProject) invocation.getArgument(0)).setId(100L);
            return 1;
        }).when(projectMapper).insert(any(BizProject.class));

        ProjectImportResultVO result = service.importProjects(request(fresh, duplicate, invalid));

        assertThat(result.getImported()).isEqualTo(1);
        assertThat(result.getSkipped()).isEqualTo(2);
        ArgumentCaptor<BizProject> projectCaptor = ArgumentCaptor.forClass(BizProject.class);
        verify(projectMapper).insert(projectCaptor.capture());
        assertThat(projectCaptor.getValue().getMaterialCompleteness()).isNull();
        assertThat(projectCaptor.getValue().getBondTerm()).isEqualTo("20 年");

        ArgumentCaptor<ProjectDataReadyEvent> eventCaptor =
                ArgumentCaptor.forClass(ProjectDataReadyEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        ProjectDataReadyEvent event = eventCaptor.getValue();
        assertThat(event.eventType()).isEqualTo(ProjectDataReadyEvent.PROJECT_NEW);
        assertThat(event.eventKey()).startsWith("PROJECT-IMPORT-");
        assertThat(event.successCount()).isEqualTo(1);
        assertThat(event.failCount()).isEqualTo(2);
        assertThat(event.projectId()).isNull();
        assertThat(event.projectIds()).containsExactly(100L);
    }

    @Test
    @DisplayName("导入项目：全部行跳过时不发布 PROJECT_NEW 事件")
    void shouldNotPublishEventWhenNothingImported() {
        ProjectImportRow duplicate = row("3401002026001", "已存在项目", true);
        when(projectMapper.selectCount(any(Wrapper.class))).thenReturn(1L);

        ProjectImportResultVO result = service.importProjects(request(duplicate));

        assertThat(result.getImported()).isZero();
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("批量删除：被任务引用的项目跳过，其余项目及其档案删除")
    void shouldSkipBoundProjectsWhenDeleting() {
        when(taskProjectMapper.selectBoundProjectIds(List.of(1L, 2L))).thenReturn(List.of(1L));
        BizProject project = new BizProject();
        project.setId(2L);
        project.setProjectCode("3401002026009");
        when(projectMapper.selectById(2L)).thenReturn(project);
        when(candidateMapper.selectOne(any(Wrapper.class))).thenReturn(null);

        ProjectDeleteResultVO result = service.deleteBatch(List.of(1L, 2L));

        assertThat(result.getDeleted()).isEqualTo(1);
        assertThat(result.getSkipped()).isEqualTo(1);
        verify(projectMapper, never()).deleteById(1L);
        verify(projectMapper).deleteById(2L);
        verify(fileMapper).delete(any(Wrapper.class));
    }

    private ProjectImportRequest request(ProjectImportRow... rows) {
        ProjectImportRequest request = new ProjectImportRequest();
        request.setSource("DEBT");
        request.setProjects(List.of(rows));
        return request;
    }

    private ProjectImportRow row(String code, String name, boolean valid) {
        ProjectImportRow row = new ProjectImportRow();
        row.setProjectCode(code);
        row.setProjectName(name);
        row.setUnit("市交通局");
        row.setApplyAmount(new BigDecimal("1000"));
        row.setValid(valid);
        return row;
    }
}
