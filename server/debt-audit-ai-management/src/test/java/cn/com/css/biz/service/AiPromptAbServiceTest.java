package cn.com.css.biz.service;

import cn.com.css.biz.ai.AiChatResult;
import cn.com.css.biz.ai.enums.AiChatScene;
import cn.com.css.biz.ai.AiModelGateway;
import cn.com.css.biz.dto.AiPromptAbRequest;
import cn.com.css.biz.dto.AiPromptAbVO;
import cn.com.css.biz.dto.KbSearchResultVO;
import cn.com.css.biz.entity.BizAiPrompt;
import cn.com.css.biz.entity.BizAiPromptAb;
import cn.com.css.biz.entity.BizAiPromptAbDetail;
import cn.com.css.biz.entity.BizRagEvalCase;
import cn.com.css.biz.mapper.BizAiPromptAbDetailMapper;
import cn.com.css.biz.mapper.BizAiPromptAbMapper;
import cn.com.css.biz.mapper.BizAiPromptMapper;
import cn.com.css.biz.mapper.BizRagEvalCaseMapper;
import cn.com.css.biz.service.impl.AiPromptAbServiceImpl;
import cn.com.css.biz.service.impl.AiPromptServiceImpl;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.mapper.SysDictItemMapper;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@ExtendWith(MockitoExtension.class)
class AiPromptAbServiceTest {

    private static final String BASE_SYSTEM = "基准系统提示词";
    private static final String TARGET_SYSTEM = "对比系统提示词";
    private static final String BASE_TEMPLATE = "资料：{{context}}\n问题：{{query}}";
    private static final String TARGET_TEMPLATE = "问题：{{query}}\n资料：{{context}}";

    @Mock
    private BizAiPromptMapper promptMapper;
    @Mock
    private BizAiPromptAbMapper abMapper;
    @Mock
    private BizAiPromptAbDetailMapper detailMapper;
    @Mock
    private BizRagEvalCaseMapper caseMapper;
    @Mock
    private KbService kbService;
    @Mock
    private AiModelGateway gateway;
    @Mock
    private SysDictItemMapper dictItemMapper;

    private AiPromptAbService service;

    @BeforeEach
    void setUp() {
        AiPromptService promptService = new AiPromptServiceImpl(promptMapper, dictItemMapper);
        service = new AiPromptAbServiceImpl(promptMapper, abMapper, detailMapper, caseMapper, kbService,
                gateway, dictItemMapper, new ObjectMapper(), promptService);
    }

    @Test
    @DisplayName("未接入模型通道时直接拒绝，不落批次与明细")
    void shouldRejectWhenModelNotConfigured() {
        when(promptMapper.selectById(1L)).thenReturn(prompt(1L, "QA", "DEFAULT", 1, BASE_SYSTEM, BASE_TEMPLATE));
        when(promptMapper.selectById(2L)).thenReturn(prompt(2L, "QA", "DEFAULT", 2, TARGET_SYSTEM, TARGET_TEMPLATE));
        when(gateway.isConfigured()).thenReturn(false);

        assertThatThrownBy(() -> service.run(trialRequest(1L, 2L, "TRIAL"), "张伟"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未接入模型通道");

        verify(gateway, never()).chat(any(AiChatScene.class), anyString(), anyString(), anyBoolean());
        verify(abMapper, never()).insert(any(BizAiPromptAb.class));
        verify(detailMapper, never()).insert(any(BizAiPromptAbDetail.class));
    }

    @Test
    @DisplayName("试跑对比两侧各调用一次模型，按思考开关透传并落库")
    void shouldRunTrialComparison() {
        when(promptMapper.selectById(1L)).thenReturn(prompt(1L, "QA", "DEFAULT", 1, BASE_SYSTEM, BASE_TEMPLATE));
        when(promptMapper.selectById(2L)).thenReturn(prompt(2L, "QA", "DEFAULT", 2, TARGET_SYSTEM, TARGET_TEMPLATE));
        when(gateway.isConfigured()).thenReturn(true);
        when(gateway.chat(AiChatScene.QA, BASE_SYSTEM, "资料：片段\n问题：资金用途", true))
                .thenReturn(result("基准回答", 120, 300, 40));
        when(gateway.chat(AiChatScene.QA, TARGET_SYSTEM, "问题：资金用途\n资料：片段", false))
                .thenReturn(result("对比回答", 200, 500, 0));
        when(abMapper.insert(any(BizAiPromptAb.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, BizAiPromptAb.class).setId(21L);
            return 1;
        });

        AiPromptAbRequest request = trialRequest(1L, 2L, "TRIAL");
        request.setBaseThinking(true);
        request.setTargetThinking(false);
        AiPromptAbVO vo = service.run(request, "张伟");

        assertThat(vo.getId()).isEqualTo(21L);
        assertThat(vo.getAbNo()).startsWith("AB-");
        assertThat(vo.getMode()).isEqualTo("TRIAL");
        assertThat(vo.getScene()).isEqualTo("QA");
        assertThat(vo.getBaseVersion()).isEqualTo(1);
        assertThat(vo.getTargetVersion()).isEqualTo(2);
        assertThat(vo.getBaseThinking()).isTrue();
        assertThat(vo.getTargetThinking()).isFalse();
        assertThat(vo.getCaseTotal()).isEqualTo(1);
        assertThat(vo.getNotice()).contains("人工判读");
        assertThat(vo.getKeywordRateDelta()).isNull();

        assertThat(vo.getDetails()).hasSize(1);
        AiPromptAbVO.Detail detail = vo.getDetails().get(0);
        assertThat(detail.getQuestion()).contains("query=资金用途");
        assertThat(detail.getBaseOutput()).isEqualTo("基准回答");
        assertThat(detail.getBaseLatencyMs()).isEqualTo(120);
        assertThat(detail.getBaseTotalTokens()).isEqualTo(300);
        assertThat(detail.getBaseReasoningTokens()).isEqualTo(40);
        assertThat(detail.getTargetOutput()).isEqualTo("对比回答");
        assertThat(detail.getTargetLatencyMs()).isEqualTo(200);
        assertThat(detail.getBaseKeywordRate()).isNull();

        ArgumentCaptor<BizAiPromptAb> abCaptor = ArgumentCaptor.forClass(BizAiPromptAb.class);
        verify(abMapper).insert(abCaptor.capture());
        assertThat(abCaptor.getValue().getInputJson()).contains("\"query\":\"资金用途\"");
        assertThat(abCaptor.getValue().getBaseThinking()).isEqualTo(1);
        assertThat(abCaptor.getValue().getTargetThinking()).isZero();
        ArgumentCaptor<BizAiPromptAbDetail> detailCaptor = ArgumentCaptor.forClass(BizAiPromptAbDetail.class);
        verify(detailMapper).insert(detailCaptor.capture());
        assertThat(detailCaptor.getValue().getAbId()).isEqualTo(21L);
    }

    @Test
    @DisplayName("试跑输入缺少所选版本占位符时拒绝执行")
    void shouldRejectMissingTrialInput() {
        when(promptMapper.selectById(1L)).thenReturn(prompt(1L, "QA", "DEFAULT", 1, BASE_SYSTEM, BASE_TEMPLATE));
        when(promptMapper.selectById(2L)).thenReturn(prompt(2L, "QA", "DEFAULT", 2, TARGET_SYSTEM, TARGET_TEMPLATE));
        when(gateway.isConfigured()).thenReturn(true);

        AiPromptAbRequest request = trialRequest(1L, 2L, "TRIAL");
        request.setInput(Map.of("query", "资金用途"));

        assertThatThrownBy(() -> service.run(request, "张伟"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("试跑输入缺少变量")
                .hasMessageContaining("context");
        verify(gateway, never()).chat(any(AiChatScene.class), anyString(), anyString(), anyBoolean());
        verify(abMapper, never()).insert(any(BizAiPromptAb.class));
    }

    @Test
    @DisplayName("对比方式、场景变体、版本归属与版本存在性均做校验")
    void shouldRejectInvalidRequest() {
        AiPromptAbRequest badMode = trialRequest(1L, 2L, "SCORE");
        assertThatThrownBy(() -> service.run(badMode, "张伟"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不支持的对比方式");

        AiPromptAbRequest badScene = trialRequest(1L, 2L, "TRIAL");
        badScene.setScene("REPORT");
        assertThatThrownBy(() -> service.run(badScene, "张伟"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("提示词场景或变体未纳管");

        AiPromptAbRequest badVariant = trialRequest(1L, 2L, "TRIAL");
        badVariant.setVariant("SINGLE");
        assertThatThrownBy(() -> service.run(badVariant, "张伟"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("提示词场景或变体未纳管");

        when(promptMapper.selectById(1L)).thenReturn(prompt(1L, "QA", "DEFAULT", 1, BASE_SYSTEM, BASE_TEMPLATE));
        when(promptMapper.selectById(2L)).thenReturn(prompt(2L, "INDICATOR", "SINGLE", 1, TARGET_SYSTEM,
                "材料：{{context}}"));
        assertThatThrownBy(() -> service.run(trialRequest(1L, 2L, "TRIAL"), "张伟"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("对比提示词版本与所选场景或变体不一致");

        assertThatThrownBy(() -> service.run(trialRequest(404L, 2L, "TRIAL"), "张伟"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("基准提示词版本不存在");
    }

    @Test
    @DisplayName("问题集批量对比按期望要点统计覆盖率、完整命中与拒答")
    void shouldAggregateBatchMetrics() {
        BizRagEvalCase first = evalCase(1L, "专项债券资金如何管理", "资金管理|专项债券", null);
        BizRagEvalCase second = evalCase(2L, "收益平衡如何测算", "收益平衡", 3);
        when(promptMapper.selectById(1L)).thenReturn(prompt(1L, "QA", "DEFAULT", 1, BASE_SYSTEM, BASE_TEMPLATE));
        when(promptMapper.selectById(2L)).thenReturn(prompt(2L, "QA", "DEFAULT", 2, TARGET_SYSTEM, TARGET_TEMPLATE));
        when(caseMapper.selectList(any())).thenReturn(List.of(first, second));
        when(kbService.search("专项债券资金如何管理", null, 5)).thenReturn(List.of(
                citation(10L, "专项债券资金管理办法", "第一章", "专项债券资金应当专款专用", 0.91)));
        when(kbService.search("收益平衡如何测算", null, 3)).thenReturn(List.of());
        when(gateway.isConfigured()).thenReturn(true);
        when(gateway.chat(eq(AiChatScene.QA), eq(BASE_SYSTEM), anyString(), eq(false)))
                .thenAnswer(invocation -> {
                    String user = invocation.getArgument(2);
                    return user.contains("收益平衡")
                            ? result("资料未提及", 50, 120, 0)
                            : result("资金管理包含专项债券", 100, 300, 10);
                });
        when(gateway.chat(eq(AiChatScene.QA), eq(TARGET_SYSTEM), anyString(), eq(false)))
                .thenAnswer(invocation -> {
                    String user = invocation.getArgument(2);
                    return user.contains("收益平衡")
                            ? result("收益平衡按覆盖倍数测算", 70, 240, 0)
                            : result("资金管理包含专项债券并按专款专用", 80, 220, 0);
                });
        when(abMapper.insert(any(BizAiPromptAb.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, BizAiPromptAb.class).setId(31L);
            return 1;
        });

        AiPromptAbVO vo = service.run(trialRequest(1L, 2L, "BATCH"), "王敏");

        assertThat(vo.getMode()).isEqualTo("BATCH");
        assertThat(vo.getCaseTotal()).isEqualTo(2);
        assertThat(vo.getBaseKeywordRate()).isEqualByComparingTo("0.5000");
        assertThat(vo.getTargetKeywordRate()).isEqualByComparingTo("1.0000");
        assertThat(vo.getKeywordRateDelta()).isEqualByComparingTo("50.00");
        assertThat(vo.getBaseFullHitCount()).isEqualTo(1);
        assertThat(vo.getTargetFullHitCount()).isEqualTo(2);
        assertThat(vo.getBaseRefusalCount()).isEqualTo(1);
        assertThat(vo.getTargetRefusalCount()).isZero();
        assertThat(vo.getBaseLatencyMs()).isEqualTo(75);
        assertThat(vo.getTargetLatencyMs()).isEqualTo(75);
        assertThat(vo.getBaseTotalTokens()).isEqualTo(210);
        assertThat(vo.getTargetTotalTokens()).isEqualTo(230);
        assertThat(vo.getBaseReasoningTokens()).isEqualTo(5);
        assertThat(vo.getNotice()).contains("期望要点");

        ArgumentCaptor<BizAiPromptAbDetail> captor = ArgumentCaptor.forClass(BizAiPromptAbDetail.class);
        verify(detailMapper, times(2)).insert(captor.capture());
        List<BizAiPromptAbDetail> details = captor.getAllValues();
        assertThat(details).extracting(BizAiPromptAbDetail::getAbId).containsExactly(31L, 31L);
        assertThat(details.get(0).getCaseId()).isEqualTo(1L);
        assertThat(details.get(0).getBaseHitKeywords()).isEqualTo(2);
        assertThat(details.get(0).getBaseKeywordTotal()).isEqualTo(2);
        assertThat(details.get(0).getBaseRefused()).isZero();
        assertThat(details.get(1).getBaseHitKeywords()).isZero();
        assertThat(details.get(1).getBaseRefused()).isEqualTo(1);
        assertThat(details.get(1).getTargetHitKeywords()).isEqualTo(1);
        assertThat(details.get(1).getTargetRefused()).isZero();
        assertThat(details.get(1).getExpectedKeywords()).isEqualTo("收益平衡");
        verify(gateway, times(4)).chat(any(AiChatScene.class), anyString(), anyString(), anyBoolean());
    }

    @Test
    @DisplayName("批量对比题数与召回条数按上限夹取，默认值生效")
    void shouldClampBatchLimitAndTopK() {
        List<BizRagEvalCase> cases = new ArrayList<>();
        for (int i = 1; i <= 25; i++) {
            cases.add(evalCase((long) i, "问题" + i, "要点", null));
        }
        when(promptMapper.selectById(1L)).thenReturn(prompt(1L, "QA", "DEFAULT", 1, BASE_SYSTEM, BASE_TEMPLATE));
        when(promptMapper.selectById(2L)).thenReturn(prompt(2L, "QA", "DEFAULT", 2, TARGET_SYSTEM, TARGET_TEMPLATE));
        when(caseMapper.selectList(any())).thenReturn(cases);
        when(kbService.search(anyString(), any(), anyInt())).thenReturn(List.of());
        when(gateway.isConfigured()).thenReturn(true);
        when(gateway.chat(any(AiChatScene.class), anyString(), anyString(), anyBoolean()))
                .thenReturn(result("要点命中", 10, 100, 0));

        AiPromptAbRequest request = trialRequest(1L, 2L, "BATCH");
        request.setLimit(99);
        request.setTopK(0);
        AiPromptAbVO vo = service.run(request, "张伟");

        assertThat(vo.getCaseTotal()).isEqualTo(20);
        assertThat(vo.getDetails()).hasSize(20);
        verify(kbService, times(20)).search(anyString(), any(), eq(1));
        verify(detailMapper, times(20)).insert(any(BizAiPromptAbDetail.class));
        assertThat(vo.getBaseKeywordRate()).isEqualByComparingTo("1.0000");
        assertThat(vo.getTargetKeywordRate()).isEqualByComparingTo("1.0000");
        assertThat(vo.getKeywordRateDelta()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("批量对比仅支持 QA 通用提示词，题库为空时拒绝")
    void shouldRestrictBatchSceneAndRequireCases() {
        when(promptMapper.selectById(1L)).thenReturn(prompt(1L, "INDICATOR", "SINGLE", 1, BASE_SYSTEM,
                "指标：{{indicator}}\n材料：{{context}}\n名称：{{docName}}\n要求：{{requirement}}"));
        when(promptMapper.selectById(2L)).thenReturn(prompt(2L, "INDICATOR", "SINGLE", 2, TARGET_SYSTEM,
                "指标：{{indicator}}\n材料：{{context}}\n名称：{{docName}}\n要求：{{requirement}}"));
        when(gateway.isConfigured()).thenReturn(true);

        AiPromptAbRequest indicator = trialRequest(1L, 2L, "BATCH");
        indicator.setScene("INDICATOR");
        indicator.setVariant("SINGLE");
        assertThatThrownBy(() -> service.run(indicator, "张伟"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("仅支持 QA 场景通用提示词");

        when(promptMapper.selectById(1L)).thenReturn(prompt(1L, "QA", "DEFAULT", 1, BASE_SYSTEM, BASE_TEMPLATE));
        when(promptMapper.selectById(2L)).thenReturn(prompt(2L, "QA", "DEFAULT", 2, TARGET_SYSTEM, TARGET_TEMPLATE));
        when(caseMapper.selectList(any())).thenReturn(List.of());
        assertThatThrownBy(() -> service.run(trialRequest(1L, 2L, "BATCH"), "张伟"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请先在 RAG 评测中维护启用的评测问题");
        verify(gateway, never()).chat(any(AiChatScene.class), anyString(), anyString(), anyBoolean());
        verify(abMapper, never()).insert(any(BizAiPromptAb.class));
    }

    @Test
    @DisplayName("历史批次只返回批次指标，明细按批次号回看")
    void shouldListHistoryAndDetail() {
        BizAiPromptAb ab = new BizAiPromptAb();
        ab.setId(5L);
        ab.setAbNo("AB-20261214120000123");
        ab.setMode(BizAiPromptAb.MODE_TRIAL);
        ab.setScene("QA");
        ab.setVariant("DEFAULT");
        ab.setCaseTotal(1);
        ab.setBaseVersion(1);
        ab.setTargetVersion(2);
        ab.setOperator("张伟");
        ab.setCreateTime(LocalDateTime.of(2026, 12, 14, 12, 0));
        when(abMapper.selectList(any())).thenReturn(List.of(ab));

        List<AiPromptAbVO> rows = service.history("QA");

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getAbNo()).isEqualTo("AB-20261214120000123");
        assertThat(rows.get(0).getMode()).isEqualTo("TRIAL");
        assertThat(rows.get(0).getDetails()).isEmpty();

        BizAiPromptAbDetail detail = new BizAiPromptAbDetail();
        detail.setAbId(5L);
        detail.setQuestion("资金如何管理");
        detail.setBaseOutput("基准输出");
        detail.setTargetOutput("对比输出");
        when(abMapper.selectById(5L)).thenReturn(ab);
        when(detailMapper.selectList(any())).thenReturn(List.of(detail));

        AiPromptAbVO vo = service.detail(5L);

        assertThat(vo.getDetails()).hasSize(1);
        assertThat(vo.getDetails().get(0).getBaseOutput()).isEqualTo("基准输出");
        assertThat(vo.getDetails().get(0).getTargetOutput()).isEqualTo("对比输出");

        assertThatThrownBy(() -> service.detail(null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("提示词对比记录不存在");
    }

    private AiPromptAbRequest trialRequest(Long baseId, Long targetId, String mode) {
        AiPromptAbRequest request = new AiPromptAbRequest();
        request.setMode(mode);
        request.setScene("QA");
        request.setVariant("DEFAULT");
        request.setBasePromptId(baseId);
        request.setTargetPromptId(targetId);
        request.setInput(Map.of("query", "资金用途", "context", "片段"));
        return request;
    }

    private AiChatResult result(String content, int latencyMs, int totalTokens, int reasoningTokens) {
        return new AiChatResult("QA", "qwen3.5-fast", content, "", 100, totalTokens - 100, reasoningTokens,
                totalTokens, 0, latencyMs);
    }

    private BizAiPrompt prompt(Long id, String scene, String variant, int version, String system, String template) {
        BizAiPrompt entity = new BizAiPrompt();
        entity.setId(id);
        entity.setScene(scene);
        entity.setVariant(variant);
        entity.setVersion(version);
        entity.setSystemPrompt(system);
        entity.setUserTemplate(template);
        entity.setStatus(BizAiPrompt.STATUS_PUBLISHED);
        entity.setBuiltin(1);
        return entity;
    }

    private BizRagEvalCase evalCase(Long id, String question, String keywords, Integer topK) {
        BizRagEvalCase item = new BizRagEvalCase();
        item.setId(id);
        item.setQuestion(question);
        item.setExpectedKeywords(keywords);
        item.setTopK(topK);
        item.setStatus(BizRagEvalCase.STATUS_ENABLED);
        return item;
    }

    private KbSearchResultVO citation(Long docId, String docName, String section, String content, Double score) {
        KbSearchResultVO vo = new KbSearchResultVO();
        vo.setDocId(docId);
        vo.setDocName(docName);
        vo.setSection(section);
        vo.setContent(content);
        vo.setScore(score);
        vo.setMethod("HYBRID");
        return vo;
    }
}
