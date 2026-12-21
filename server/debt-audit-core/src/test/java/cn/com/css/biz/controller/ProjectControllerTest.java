package cn.com.css.biz.controller;

import cn.com.css.biz.dto.ProjectBatchDeleteRequest;
import cn.com.css.biz.dto.ProjectDeleteResultVO;
import cn.com.css.biz.dto.ProjectImportRequest;
import cn.com.css.biz.dto.ProjectImportResultVO;
import cn.com.css.biz.dto.ProjectImportRow;
import cn.com.css.biz.service.ProjectMemberService;
import cn.com.css.biz.service.ProjectService;
import cn.com.css.system.audit.annotation.AuditLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.multipart.MultipartFile;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectControllerTest {

    @Mock
    private ProjectService projectService;
    @Mock
    private ProjectMemberService projectMemberService;

    private ProjectController controller;

    @BeforeEach
    void setUp() {
        controller = new ProjectController(projectService, projectMemberService);
    }

    @Test
    @DisplayName("导入接口返回导入与跳过数量")
    void shouldReturnImportResult() {
        ProjectImportResultVO result = new ProjectImportResultVO();
        result.setImported(2);
        result.setSkipped(1);
        when(projectService.importProjects(any())).thenReturn(result);

        var response = controller.importProjects(new ProjectImportRequest());

        assertThat(response.getData().getImported()).isEqualTo(2);
        assertThat(response.getData().getSkipped()).isEqualTo(1);
    }

    @Test
    @DisplayName("Excel 解析接口透传文件")
    void shouldParseExcelFile() {
        MultipartFile file = org.mockito.Mockito.mock(MultipartFile.class);
        ProjectImportRow row = new ProjectImportRow();
        row.setProjectName("片区路网改造工程");
        when(projectService.parseExcel(file)).thenReturn(List.of(row));

        var response = controller.parseExcel(file);

        assertThat(response.getData()).singleElement()
                .satisfies(item -> assertThat(item.getProjectName()).isEqualTo("片区路网改造工程"));
    }

    @Test
    @DisplayName("批量删除接口返回删除与跳过数量")
    void shouldDeleteBatch() {
        ProjectBatchDeleteRequest request = new ProjectBatchDeleteRequest();
        request.setIds(List.of(1L, 2L));
        ProjectDeleteResultVO result = new ProjectDeleteResultVO();
        result.setDeleted(1);
        result.setSkipped(1);
        when(projectService.deleteBatch(request.getIds())).thenReturn(result);

        var response = controller.deleteBatch(request);

        assertThat(response.getData().getDeleted()).isEqualTo(1);
        verify(projectService).deleteBatch(List.of(1L, 2L));
    }

    @Test
    @DisplayName("导入与删除接口配置权限点及审计日志")
    void shouldDeclarePermissionsAndAudit() throws Exception {
        Method importMethod = ProjectController.class.getMethod("importProjects", ProjectImportRequest.class);
        assertThat(importMethod.getAnnotation(PreAuthorize.class).value()).contains("project:import");
        assertThat(importMethod.getAnnotation(AuditLog.class)).isNotNull();

        Method deleteMethod = ProjectController.class.getMethod("deleteBatch", ProjectBatchDeleteRequest.class);
        assertThat(deleteMethod.getAnnotation(PreAuthorize.class).value()).contains("project:delete");
        assertThat(deleteMethod.getAnnotation(AuditLog.class)).isNotNull();
    }
}
