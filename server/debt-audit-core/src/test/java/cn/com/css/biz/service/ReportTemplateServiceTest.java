package cn.com.css.biz.service;

import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.ReportTemplateSaveRequest;
import cn.com.css.biz.dto.ReportTemplateVO;
import cn.com.css.biz.entity.BizReportTemplate;
import cn.com.css.biz.entity.BizReportTemplateVersion;
import cn.com.css.biz.mapper.BizReportTemplateMapper;
import cn.com.css.biz.mapper.BizReportTemplateVersionMapper;
import cn.com.css.biz.service.impl.ReportTemplateServiceImpl;
import cn.com.css.common.exception.BizException;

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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

@ExtendWith(MockitoExtension.class)
class ReportTemplateServiceTest {

    @Mock
    private BizReportTemplateMapper templateMapper;
    @Mock
    private BizReportTemplateVersionMapper versionMapper;

    private ReportTemplateService service;

    @BeforeEach
    void setUp() {
        service = new ReportTemplateServiceImpl(templateMapper, versionMapper);
        LoginUser user = new LoginUser(9L, "auditor", "张复核", 2L, List.of("AUDIT_ADMIN"), List.of());
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(user, null));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("保存模板版本号自动 +0.1 并写入版本快照")
    void shouldBumpVersionAndSnapshot() {
        BizReportTemplate template = template("V1.0");
        when(templateMapper.selectById(1L)).thenReturn(template);
        when(versionMapper.selectVersion(1L, "V1.1")).thenReturn(null);

        ReportTemplateSaveRequest request = new ReportTemplateSaveRequest();
        request.setContentHtml("<h2>一、项目基本情况</h2>");
        request.setConfigJson("{}");
        request.setChangeNote("补充章节");

        service.save(1L, request);

        assertThat(template.getVersion()).isEqualTo("V1.1");
        assertThat(template.getUpdatedBy()).isEqualTo("张复核");
        ArgumentCaptor<BizReportTemplateVersion> captor =
                ArgumentCaptor.forClass(BizReportTemplateVersion.class);
        verify(versionMapper).insert(captor.capture());
        assertThat(captor.getValue().getVersionNo()).isEqualTo("V1.1");
        assertThat(captor.getValue().getChangeNote()).isEqualTo("补充章节");
        assertThat(captor.getValue().getCreatedName()).isEqualTo("张复核");
    }

    @Test
    @DisplayName("保存时正文为空拒绝提交")
    void shouldRejectEmptyContent() {
        ReportTemplateSaveRequest request = new ReportTemplateSaveRequest();
        request.setContentHtml("  ");

        assertThatThrownBy(() -> service.save(1L, request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("报告正文不能为空");
        verify(templateMapper, never()).updateById(any(BizReportTemplate.class));
    }

    @Test
    @DisplayName("版本回溯以历史内容生成新版本并记录来源版本")
    void shouldRollbackToNewVersion() {
        BizReportTemplate template = template("V1.1");
        when(templateMapper.selectById(1L)).thenReturn(template);
        BizReportTemplateVersion version = new BizReportTemplateVersion();
        version.setId(88L);
        version.setTemplateId(1L);
        version.setVersionNo("V1.0");
        version.setContentHtml("<h2>一、项目基本情况</h2><p>历史版本</p>");
        when(versionMapper.selectById(88L)).thenReturn(version);
        when(versionMapper.selectVersion(1L, "V1.2")).thenReturn(null);

        service.rollback(1L, 88L);

        assertThat(template.getVersion()).isEqualTo("V1.2");
        assertThat(template.getContentHtml()).contains("历史版本");
        ArgumentCaptor<BizReportTemplateVersion> captor =
                ArgumentCaptor.forClass(BizReportTemplateVersion.class);
        verify(versionMapper).insert(captor.capture());
        assertThat(captor.getValue().getChangeNote()).isEqualTo("回溯至 V1.0");
    }

    @Test
    @DisplayName("模板名称重复时拒绝新建")
    void shouldRejectDuplicateName() {
        when(templateMapper.selectList(any())).thenReturn(List.of(template("V1.0")));

        cn.com.css.biz.dto.ReportTemplateCreateRequest request =
                new cn.com.css.biz.dto.ReportTemplateCreateRequest();
        request.setName("专项债券项目审核报告（标准版）");

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("模板名称已存在");
        verify(templateMapper, never()).insert(any(BizReportTemplate.class));
    }

    @Test
    @DisplayName("新建模板从 V1.0 起版并复制当前正文")
    void shouldCreateTemplateFromCurrentContent() {
        when(templateMapper.selectList(any())).thenReturn(List.of());
        when(templateMapper.selectById(any())).thenReturn(template("V1.0"));
        when(versionMapper.selectVersion(any(), any())).thenReturn(null);

        cn.com.css.biz.dto.ReportTemplateCreateRequest request =
                new cn.com.css.biz.dto.ReportTemplateCreateRequest();
        request.setName("精简版");
        request.setContentHtml("<h2>一、项目基本情况</h2>");

        ReportTemplateVO vo = service.create(request);

        assertThat(vo).isNotNull();
        ArgumentCaptor<BizReportTemplate> captor = ArgumentCaptor.forClass(BizReportTemplate.class);
        verify(templateMapper).insert(captor.capture());
        assertThat(captor.getValue().getVersion()).isEqualTo("V1.0");
        assertThat(captor.getValue().getContentHtml()).contains("一、项目基本情况");
        assertThat(captor.getValue().getCreatedBy()).isEqualTo("张复核");
    }

    private BizReportTemplate template(String version) {
        BizReportTemplate template = new BizReportTemplate();
        template.setId(1L);
        template.setName("专项债券项目审核报告（标准版）");
        template.setVersion(version);
        template.setContentHtml("<h2>一、项目基本情况</h2>");
        template.setStatus(1);
        return template;
    }
}
