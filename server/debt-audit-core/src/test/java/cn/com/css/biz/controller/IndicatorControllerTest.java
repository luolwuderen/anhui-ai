package cn.com.css.biz.controller;

import cn.com.css.biz.dto.IndicatorGroupVO;
import cn.com.css.biz.dto.IndicatorPromptPolishRequest;
import cn.com.css.biz.dto.IndicatorTestRequest;
import cn.com.css.biz.dto.IndicatorTestResultVO;
import cn.com.css.biz.dto.IndicatorTreeVO;
import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.service.IndicatorPromptService;
import cn.com.css.biz.service.IndicatorService;
import cn.com.css.system.audit.annotation.AuditLog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.multipart.MultipartFile;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IndicatorControllerTest {

    @Mock
    private IndicatorService indicatorService;
    @Mock
    private IndicatorPromptService indicatorPromptService;
    @InjectMocks
    private IndicatorController controller;

    @Test
    @DisplayName("指标树、选项与详情返回服务结果")
    void shouldReturnTreeOptionsAndDetail() {
        IndicatorTreeVO tree = new IndicatorTreeVO();
        IndicatorGroupVO group = new IndicatorGroupVO();
        group.setName("实施方案指标");
        tree.getGroups().add(group);
        tree.setTotal(35);
        when(indicatorService.tree(null, null)).thenReturn(tree);
        BizIndicator detail = new BizIndicator();
        detail.setCode("IMPL-A01");
        when(indicatorService.get(1L)).thenReturn(detail);
        when(indicatorService.options()).thenReturn(List.of());

        assertThat(controller.tree(null, null).getData().getTotal()).isEqualTo(35);
        assertThat(controller.detail(1L).getData().getCode()).isEqualTo("IMPL-A01");
        assertThat(controller.options().getData()).isEmpty();
    }

    @Test
    @DisplayName("试提取接口透传请求并返回结果")
    void shouldDelegateTest() {
        IndicatorTestRequest request = new IndicatorTestRequest();
        IndicatorTestResultVO result = new IndicatorTestResultVO();
        result.setValue("45,300");
        when(indicatorService.test(1L, request)).thenReturn(result);

        assertThat(controller.test(1L, request).getData().getValue()).isEqualTo("45,300");
    }

    @Test
    @DisplayName("上传本地材料试提取委托服务并复用指标试提取权限")
    void shouldDelegateUploadTest() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "材料.txt", "text/plain", "内容".getBytes());
        IndicatorTestResultVO result = new IndicatorTestResultVO();
        result.setValue("测试项目");
        when(indicatorService.testUpload(1L, file, "提取项目名称")).thenReturn(result);

        assertThat(controller.testFile(1L, file, "提取项目名称").getData().getValue()).isEqualTo("测试项目");

        Method method = IndicatorController.class.getMethod("testFile",
                Long.class, MultipartFile.class, String.class);
        assertThat(method.getAnnotation(PreAuthorize.class).value()).contains("indicator:test");
        assertThat(method.getAnnotation(AuditLog.class)).isNotNull();
    }

    @Test
    @DisplayName("AI 美化提示词接口委托服务并配置修改权限及审计日志")
    void shouldDelegatePolishPrompt() throws Exception {
        IndicatorPromptPolishRequest request = new IndicatorPromptPolishRequest();
        request.setPromptExtract("提取项目名称");
        when(indicatorPromptService.beautify(1L, request)).thenReturn("请提取实施方案中的项目名称");

        assertThat(controller.polishPrompt(1L, request).getData())
                .isEqualTo("请提取实施方案中的项目名称");

        Method method = IndicatorController.class.getMethod("polishPrompt",
                Long.class, IndicatorPromptPolishRequest.class);
        assertThat(method.getAnnotation(PreAuthorize.class).value()).contains("indicator:update");
        assertThat(method.getAnnotation(AuditLog.class)).isNotNull();
    }

    @Test
    @DisplayName("增删改与导入接口配置权限点及审计日志")
    void shouldDeclarePermissionsAndAudit() throws Exception {
        Method create = IndicatorController.class.getMethod("create",
                cn.com.css.biz.dto.IndicatorSaveRequest.class);
        assertThat(create.getAnnotation(PreAuthorize.class).value()).contains("indicator:create");
        assertThat(create.getAnnotation(AuditLog.class)).isNotNull();

        Method update = IndicatorController.class.getMethod("update", Long.class,
                cn.com.css.biz.dto.IndicatorSaveRequest.class);
        assertThat(update.getAnnotation(PreAuthorize.class).value()).contains("indicator:update");
        assertThat(update.getAnnotation(AuditLog.class)).isNotNull();

        Method status = IndicatorController.class.getMethod("updateStatus", Long.class, String.class);
        assertThat(status.getAnnotation(PreAuthorize.class).value()).contains("indicator:status");
        assertThat(status.getAnnotation(AuditLog.class)).isNotNull();

        Method move = IndicatorController.class.getMethod("move", Long.class,
                cn.com.css.biz.dto.IndicatorMoveRequest.class);
        assertThat(move.getAnnotation(PreAuthorize.class).value()).contains("indicator:move");

        Method delete = IndicatorController.class.getMethod("delete", Long.class);
        assertThat(delete.getAnnotation(PreAuthorize.class).value()).contains("indicator:delete");
        assertThat(delete.getAnnotation(AuditLog.class)).isNotNull();

        Method template = IndicatorController.class.getMethod("importTemplate");
        assertThat(template.getAnnotation(PreAuthorize.class).value()).contains("indicator:import");

        Method preview = IndicatorController.class.getMethod("importPreview", MultipartFile.class);
        assertThat(preview.getAnnotation(PreAuthorize.class).value()).contains("indicator:import");

        Method confirm = IndicatorController.class.getMethod("importConfirm", List.class);
        assertThat(confirm.getAnnotation(PreAuthorize.class).value()).contains("indicator:import");

        Method test = IndicatorController.class.getMethod("test", Long.class, IndicatorTestRequest.class);
        assertThat(test.getAnnotation(PreAuthorize.class).value()).contains("indicator:test");
    }
}
