package cn.com.css.biz.service;

import cn.com.css.biz.dto.AiPromptSaveRequest;
import cn.com.css.biz.dto.AiPromptVO;
import cn.com.css.biz.entity.BizAiPrompt;
import cn.com.css.biz.mapper.BizAiPromptMapper;
import cn.com.css.biz.service.impl.AiPromptServiceImpl;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.mapper.SysDictItemMapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

@ExtendWith(MockitoExtension.class)
class AiPromptServiceTest {

    @Mock
    private BizAiPromptMapper promptMapper;
    @Mock
    private SysDictItemMapper dictItemMapper;

    private AiPromptService service;

    @BeforeEach
    void setUp() {
        service = new AiPromptServiceImpl(promptMapper, dictItemMapper);
    }

    @Test
    @DisplayName("新建草稿按同场景同变体递增版本号，占位符取自内置清单")
    void shouldCreateDraftWithNextVersion() {
        when(promptMapper.selectList(any())).thenReturn(List.of(
                prompt(1L, "QA", "DEFAULT", 3, BizAiPrompt.STATUS_PUBLISHED)));

        AiPromptVO vo = service.create(request(" QA ", " DEFAULT ", "系统提示词",
                "知识库资料片段：\n{{context}}\n问题：{{query}}"), "张伟");

        ArgumentCaptor<BizAiPrompt> captor = ArgumentCaptor.forClass(BizAiPrompt.class);
        verify(promptMapper).insert(captor.capture());
        BizAiPrompt saved = captor.getValue();
        assertThat(saved.getScene()).isEqualTo("QA");
        assertThat(saved.getVariant()).isEqualTo("DEFAULT");
        assertThat(saved.getVersion()).isEqualTo(4);
        assertThat(saved.getVariables()).isEqualTo("query,context");
        assertThat(saved.getStatus()).isEqualTo(BizAiPrompt.STATUS_DRAFT);
        assertThat(saved.getBuiltin()).isZero();
        assertThat(saved.getOperator()).isEqualTo("张伟");
        assertThat(vo.getStatus()).isEqualTo(BizAiPrompt.STATUS_DRAFT);
        assertThat(vo.getEffective()).isFalse();
    }

    @Test
    @DisplayName("场景未纳管或不支持该变体时拒绝新建")
    void shouldRejectUnsupportedSceneOrVariant() {
        assertThatThrownBy(() -> service.create(request("REPORT", "DEFAULT", "系统", "{{query}}"), "张伟"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("提示词场景未纳管");

        assertThatThrownBy(() -> service.create(request("QA", "SINGLE", "系统",
                "{{query}}{{context}}"), "张伟"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不支持的提示词变体");
        verify(promptMapper, never()).insert(any(BizAiPrompt.class));
    }

    @Test
    @DisplayName("用户模板缺少必需占位符或含未声明占位符时拒绝保存")
    void shouldValidatePlaceholders() {
        assertThatThrownBy(() -> service.create(request("QA", "DEFAULT", "系统", "问题：{{query}}"), "张伟"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("缺少必需占位符")
                .hasMessageContaining("{{context}}");

        assertThatThrownBy(() -> service.create(request("QA", "DEFAULT", "系统",
                "{{context}}{{query}}{{extra}}"), "张伟"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未声明占位符")
                .hasMessageContaining("{{extra}}");
        verify(promptMapper, never()).insert(any(BizAiPrompt.class));
    }

    @Test
    @DisplayName("新增草稿时未显式指定变体则按 DEFAULT 处理")
    void shouldDefaultVariantWhenBlank() {
        when(promptMapper.selectList(any())).thenReturn(List.of());

        AiPromptVO vo = service.create(request("RULE", "  ", "系统",
                "{{code}}{{name}}{{content}}{{text}}"), "张伟");

        assertThat(vo.getVariant()).isEqualTo(BizAiPrompt.VARIANT_DEFAULT);
        assertThat(vo.getVersion()).isEqualTo(1);
    }

    @Test
    @DisplayName("仅草稿可编辑，编辑保留版本号与占位符清单")
    void shouldUpdateDraftOnly() {
        BizAiPrompt draft = prompt(5L, "QA", "DEFAULT", 2, BizAiPrompt.STATUS_DRAFT);
        when(promptMapper.selectById(5L)).thenReturn(draft);

        AiPromptVO vo = service.update(5L, request("QA", "DEFAULT", "新的系统提示词",
                "资料：{{context}}\n问题：{{query}}"), "王敏");

        assertThat(vo.getSystemPrompt()).isEqualTo("新的系统提示词");
        assertThat(vo.getVersion()).isEqualTo(2);
        assertThat(vo.getOperator()).isEqualTo("王敏");
        verify(promptMapper).updateById(draft);

        BizAiPrompt published = prompt(6L, "QA", "DEFAULT", 1, BizAiPrompt.STATUS_PUBLISHED);
        when(promptMapper.selectById(6L)).thenReturn(published);
        assertThatThrownBy(() -> service.update(6L, request("QA", "DEFAULT", "系统",
                "{{query}}{{context}}"), "王敏"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("仅草稿版本可编辑");
    }

    @Test
    @DisplayName("发布时归档同场景同变体旧发布版本并记录发布时间")
    void shouldArchiveOldPublishedOnPublish() {
        BizAiPrompt draft = prompt(7L, "QA", "DEFAULT", 2, BizAiPrompt.STATUS_DRAFT);
        BizAiPrompt oldPublished = prompt(1L, "QA", "DEFAULT", 1, BizAiPrompt.STATUS_PUBLISHED);
        when(promptMapper.selectById(7L)).thenReturn(draft);
        when(promptMapper.selectList(any())).thenReturn(List.of(oldPublished));

        AiPromptVO vo = service.publish(7L, "张伟");

        assertThat(oldPublished.getStatus()).isEqualTo(BizAiPrompt.STATUS_ARCHIVED);
        assertThat(draft.getStatus()).isEqualTo(BizAiPrompt.STATUS_PUBLISHED);
        assertThat(draft.getPublishTime()).isNotNull();
        assertThat(vo.getEffective()).isTrue();
        verify(promptMapper, times(2)).updateById(any(BizAiPrompt.class));

        BizAiPrompt archived = prompt(8L, "QA", "DEFAULT", 1, BizAiPrompt.STATUS_ARCHIVED);
        when(promptMapper.selectById(8L)).thenReturn(archived);
        assertThatThrownBy(() -> service.publish(8L, "张伟"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("仅草稿版本可发布");
    }

    @Test
    @DisplayName("复制历史版本生成新草稿并沿用原文与占位符")
    void shouldCopyAsNewDraft() {
        BizAiPrompt source = prompt(9L, "INDICATOR", "SINGLE", 2, BizAiPrompt.STATUS_ARCHIVED);
        when(promptMapper.selectById(9L)).thenReturn(source);
        when(promptMapper.selectList(any())).thenReturn(List.of(source));

        AiPromptVO vo = service.copy(9L, "李晨霞");

        ArgumentCaptor<BizAiPrompt> captor = ArgumentCaptor.forClass(BizAiPrompt.class);
        verify(promptMapper).insert(captor.capture());
        BizAiPrompt saved = captor.getValue();
        assertThat(saved.getVersion()).isEqualTo(3);
        assertThat(saved.getStatus()).isEqualTo(BizAiPrompt.STATUS_DRAFT);
        assertThat(saved.getScene()).isEqualTo("INDICATOR");
        assertThat(saved.getVariant()).isEqualTo("SINGLE");
        assertThat(saved.getUserTemplate()).isEqualTo(source.getUserTemplate());
        assertThat(saved.getRemark()).isEqualTo("复制自 v2");
        assertThat(vo.getBuiltin()).isFalse();
    }

    @Test
    @DisplayName("仅草稿可删除，发布版本需先归档后保留")
    void shouldDeleteDraftOnly() {
        BizAiPrompt draft = prompt(11L, "QA", "DEFAULT", 2, BizAiPrompt.STATUS_DRAFT);
        when(promptMapper.selectById(11L)).thenReturn(draft);
        service.deleteDraft(11L);
        verify(promptMapper).deleteById(11L);

        BizAiPrompt published = prompt(12L, "QA", "DEFAULT", 1, BizAiPrompt.STATUS_PUBLISHED);
        when(promptMapper.selectById(12L)).thenReturn(published);
        assertThatThrownBy(() -> service.deleteDraft(12L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("仅草稿版本可删除");
        verify(promptMapper, never()).deleteById(12L);

        assertThatThrownBy(() -> service.detail(99L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("提示词版本不存在");
    }

    @Test
    @DisplayName("运行时优先取已发布版本，缺失时回落内置默认")
    void shouldResolvePublishedOrFallback() {
        BizAiPrompt published = prompt(3L, "QA", "DEFAULT", 2, BizAiPrompt.STATUS_PUBLISHED);
        published.setSystemPrompt("库内系统提示词");
        published.setUserTemplate("资料：{{context}}/?{{query}}");
        when(promptMapper.selectList(any())).thenReturn(List.of(published));

        AiPromptService.ResolvedPrompt resolved = service.resolve("QA", "DEFAULT");

        assertThat(resolved.builtinFallback()).isFalse();
        assertThat(resolved.id()).isEqualTo(3L);
        assertThat(resolved.version()).isEqualTo(2);
        assertThat(resolved.system()).isEqualTo("库内系统提示词");

        when(promptMapper.selectList(any())).thenReturn(List.of());
        AiPromptService.ResolvedPrompt fallback = service.resolve("INDICATOR", "BATCH");
        assertThat(fallback.builtinFallback()).isTrue();
        assertThat(fallback.id()).isNull();
        assertThat(fallback.version()).isZero();
        assertThat(fallback.system()).contains("一次性提取多个指标值");
        assertThat(fallback.userTemplate()).contains("{{indicators}}");

        assertThatThrownBy(() -> service.resolve("REPORT", "DEFAULT"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("场景提示词未纳管");
    }

    @Test
    @DisplayName("渲染模板替换变量，缺失变量按空值处理且不残留占位符")
    void shouldRenderTemplate() {
        assertThat(service.render("问题：{{query}}；资料：{{ context }}",
                Map.of("query", "资金用途", "context", "片段内容")))
                .isEqualTo("问题：资金用途；资料：片段内容");

        assertThat(service.render("问题：{{query}}；资料：{{context}}", Map.of("query", "资金用途")))
                .isEqualTo("问题：资金用途；资料：");

        assertThat(service.render(null, Map.of())).isEmpty();
        assertThat(service.render("无条件渲染", null)).isEqualTo("无条件渲染");
    }

    @Test
    @DisplayName("列表中未纳管场景直接拒绝，纳管场景按版本倒序返回并补字典名称")
    void shouldListPromptsByScene() {
        assertThatThrownBy(() -> service.prompts("REPORT"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("提示词场景未纳管");

        BizAiPrompt newest = prompt(2L, "QA", "DEFAULT", 2, BizAiPrompt.STATUS_DRAFT);
        BizAiPrompt older = prompt(1L, "QA", "DEFAULT", 1, BizAiPrompt.STATUS_PUBLISHED);
        when(promptMapper.selectList(any())).thenReturn(List.of(newest, older));

        List<AiPromptVO> rows = service.prompts("QA");

        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).getVersion()).isEqualTo(2);
        assertThat(rows.get(0).getSceneName()).isEqualTo("QA");
        assertThat(rows.get(1).getEffective()).isTrue();
    }

    private AiPromptSaveRequest request(String scene, String variant, String system, String template) {
        AiPromptSaveRequest request = new AiPromptSaveRequest();
        request.setScene(scene);
        request.setVariant(variant);
        request.setSystemPrompt(system);
        request.setUserTemplate(template);
        request.setRemark("调优测试");
        return request;
    }

    private BizAiPrompt prompt(Long id, String scene, String variant, int version, String status) {
        BizAiPrompt entity = new BizAiPrompt();
        entity.setId(id);
        entity.setScene(scene);
        entity.setVariant(variant);
        entity.setVersion(version);
        entity.setSystemPrompt("系统提示词 v" + version);
        entity.setUserTemplate("{{query}}{{context}}");
        entity.setVariables("query,context");
        entity.setStatus(status);
        entity.setBuiltin(1);
        return entity;
    }
}
