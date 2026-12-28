package cn.com.css.biz.workflow.node;

import cn.com.css.biz.ai.AiChatResult;
import cn.com.css.biz.ai.enums.AiChatScene;
import cn.com.css.biz.ai.AiModelGateway;
import cn.com.css.biz.ai.component.DocumentParseClient;
import cn.com.css.biz.dto.DocumentParseResult;
import cn.com.css.biz.dto.KbSearchResultVO;
import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.entity.BizIndicatorValue;
import cn.com.css.biz.entity.BizKbDoc;
import cn.com.css.biz.entity.BizKbLib;
import cn.com.css.biz.entity.BizParseTask;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizProjectArchive;
import cn.com.css.biz.entity.BizProjectFile;
import cn.com.css.biz.entity.BizRule;
import cn.com.css.biz.mapper.BizIndicatorMapper;
import cn.com.css.biz.mapper.BizIndicatorValueMapper;
import cn.com.css.biz.mapper.BizParseTaskMapper;
import cn.com.css.biz.mapper.BizProjectArchiveMapper;
import cn.com.css.biz.mapper.BizProjectFileMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizRuleMapper;
import cn.com.css.biz.rule.RuleExpressionEngine;
import cn.com.css.biz.service.IndicatorExtractService;
import cn.com.css.biz.service.IndicatorValueService;
import cn.com.css.biz.service.KbService;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.mapper.SysDictItemMapper;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.common.exception.BizException;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 业务节点处理器单测：覆盖真实服务接入、未配置降级与参数缺失三类口径。
 */
@ExtendWith(MockitoExtension.class)
class WorkflowNodeHandlersTest {

    @Mock
    private BizProjectMapper projectMapper;

    @Mock
    private BizProjectArchiveMapper projectArchiveMapper;

    @Mock
    private BizParseTaskMapper parseTaskMapper;

    @Mock
    private BizProjectFileMapper projectFileMapper;

    @Mock
    private ProjectComplianceResolver complianceResolver;

    @Mock
    private BudgetEvidenceResolver budgetEvidenceResolver;

    @Mock
    private CostEvidenceResolver costEvidenceResolver;

    @Mock
    private RevenueEvidenceResolver revenueEvidenceResolver;

    @Mock
    private BizIndicatorMapper indicatorMapper;

    @Mock
    private BizRuleMapper ruleMapper;

    @Mock
    private BizIndicatorValueMapper indicatorValueMapper;

    @Mock
    private SysDictItemMapper dictItemMapper;

    @Mock
    private IndicatorValueService indicatorValueService;

    @Mock
    private DocumentParseClient parseClient;

    @Mock
    private KbService kbService;

    @Mock
    private IndicatorExtractService extractService;

    @Mock
    private AiModelGateway gateway;

    @BeforeEach
    void initTableInfo() {
        // 纯 Mockito 单测没有 MyBatis 启动流程，需手动初始化实体列缓存供 Lambda 条件构造使用
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, BizProject.class);
        TableInfoHelper.initTableInfo(assistant, BizProjectFile.class);
        TableInfoHelper.initTableInfo(assistant, BizParseTask.class);
        TableInfoHelper.initTableInfo(assistant, BizIndicator.class);
        TableInfoHelper.initTableInfo(assistant, BizIndicatorValue.class);
        TableInfoHelper.initTableInfo(assistant, BizRule.class);
        TableInfoHelper.initTableInfo(assistant, SysDictItem.class);
    }

    @Test
    @DisplayName("接入节点：项目命中时补齐基础信息并归一材料列表")
    void inputNodeFillsProjectAndFiles() {
        BizProject project = new BizProject();
        project.setId(7L);
        project.setProjectCode("P-2026-001");
        project.setProjectName("雨污分流改造工程");
        project.setRegion("市本级");
        when(projectMapper.selectById(7L)).thenReturn(project);

        Map<String, Object> input = new LinkedHashMap<>();
        input.put("projectId", 7);
        input.put("files", List.of(Map.of("fileName", "实施方案.docx")));

        Map<String, Object> output = new InputNodeHandler(projectMapper)
                .handle(node(WorkflowNodeTypes.INPUT), input, Map.of());

        assertThat(output).containsEntry("projectFound", true)
                .containsEntry("projectCode", "P-2026-001")
                .containsEntry("fileCount", 1);
        List<?> files = (List<?>) output.get("files");
        assertThat(files).hasSize(1);
        assertThat(map(files.get(0)))
                .containsEntry("fileType", "DOCX")
                .containsEntry("parseRoute", "DOCX");
    }

    @Test
    @DisplayName("接入节点：项目不存在时如实标注，不补造项目字段")
    void inputNodeMarksMissingProject() {
        when(projectMapper.selectById(99L)).thenReturn(null);

        Map<String, Object> output = new InputNodeHandler(projectMapper)
                .handle(node(WorkflowNodeTypes.INPUT), Map.of("projectId", 99), Map.of());

        assertThat(output).containsEntry("projectFound", false).containsEntry("fileCount", 0);
        assertThat(output).doesNotContainKey("projectName");
        assertThat(output.get("message")).asString().contains("不存在");
    }

    @Test
    @DisplayName("格式归一：扩展名无法识别时标注 UNKNOWN 并提示人工指定")
    void formatNodeMarksUnknownFiles() {
        Map<String, Object> input = Map.of("files", List.of(
                Map.of("fileName", "扫描件-批复.pdf"),
                Map.of("fileName", "附件材料.bin")));

        Map<String, Object> output = new FormatNodeHandler()
                .handle(node(WorkflowNodeTypes.FORMAT), input, Map.of());

        assertThat(output).containsEntry("fileCount", 2).containsEntry("unknownCount", 1)
                .containsEntry("degraded", true);
        List<?> files = (List<?>) output.get("files");
        assertThat(map(files.get(0))).containsEntry("parseRoute", "OCR");
        assertThat(map(files.get(1))).containsEntry("fileType", "UNKNOWN");
    }

    @Test
    @DisplayName("解析节点：未接入解析服务时降级且不编造正文")
    void parseNodeDegradesWhenNotConfigured() {
        when(parseClient.isConfigured()).thenReturn(false);

        Map<String, Object> output = new DocumentParseNodeHandler(parseClient)
                .handle(node(WorkflowNodeTypes.PARSE),
                        Map.of("files", List.of(Map.of("fileName", "实施方案.pdf", "fileUrl", "http://x/1.pdf"))),
                        Map.of());

        assertThat(output).containsEntry("parsed", false)
                .containsEntry("parseMethod", DocumentParseNodeHandler.METHOD_UNAVAILABLE)
                .containsEntry("degraded", true);
        assertThat(output).doesNotContainKey("text");
        verify(parseClient, never()).parse(any(), any(), any(), any());
    }

    @Test
    @DisplayName("解析节点：真实解析成功输出页数与正文")
    void parseNodeReturnsRealResult() {
        DocumentParseResult result = new DocumentParseResult();
        result.setPageCount(12);
        result.setTableCount(3);
        result.setStampCount(1);
        result.setTextLength(5);
        result.setConfidence(new BigDecimal("0.9700"));
        result.setText("项目总投资 1.2 亿元。");
        when(parseClient.isConfigured()).thenReturn(true);
        when(parseClient.parse("http://x/1.pdf", "实施方案.pdf", "PDF", "TEXT_LAYER")).thenReturn(result);

        Map<String, Object> output = new DocumentParseNodeHandler(parseClient)
                .handle(node(WorkflowNodeTypes.PARSE),
                        Map.of("files", List.of(Map.of("fileName", "实施方案.pdf", "fileUrl", "http://x/1.pdf"))),
                        Map.of());

        assertThat(output).containsEntry("parsed", true)
                .containsEntry("parseMethod", DocumentParseNodeHandler.METHOD_REAL)
                .containsEntry("pageCount", 12)
                .containsEntry("text", "项目总投资 1.2 亿元。")
                .containsEntry("degraded", false);
    }

    @Test
    @DisplayName("OCR 节点：强制按 OCR 路由调用解析服务")
    void ocrNodeForcesOcrRoute() {
        when(parseClient.isConfigured()).thenReturn(true);
        when(parseClient.parse(anyString(), anyString(), anyString(), eq("OCR")))
                .thenReturn(new DocumentParseResult());

        new DocumentParseNodeHandler(parseClient)
                .handle(node(WorkflowNodeTypes.OCR),
                        Map.of("files", List.of(Map.of("fileName", "扫描件.pdf", "fileUrl", "http://x/2.pdf"))),
                        Map.of());

        verify(parseClient).parse("http://x/2.pdf", "扫描件.pdf", "PDF", "OCR");
    }

    @Test
    @DisplayName("知识入库节点：缺少正文时不回填知识库")
    void ragIndexSkippedWithoutText() {
        Map<String, Object> output = new RagIndexNodeHandler(kbService)
                .handle(node(WorkflowNodeTypes.RAG), Map.of("fileName", "实施方案.pdf"), Map.of());

        assertThat(output).containsEntry("indexed", false).containsEntry("degraded", true);
        assertThat(output.get("message")).asString().contains("缺少正文");
        verify(kbService, never()).backfillFromParse(any(), any(), any(), any());
    }

    @Test
    @DisplayName("知识入库节点：回填成功输出切片与索引方式，并透传项目归属")
    void ragIndexBackfillsText() {
        BizKbDoc doc = new BizKbDoc();
        doc.setId(5L);
        doc.setLibId(2L);
        doc.setDocName("实施方案.pdf");
        doc.setChunkCount(18);
        doc.setSliceSource(KbService.SOURCE_TEXT);
        doc.setIndexMethod("KEYWORD");
        when(kbService.backfillFromParse("实施方案.pdf", 12, "项目总投资 1.2 亿元。", 9L)).thenReturn(doc);

        Map<String, Object> output = new RagIndexNodeHandler(kbService)
                .handle(node(WorkflowNodeTypes.RAG),
                        Map.of("projectId", 9, "fileName", "实施方案.pdf", "pageCount", 12,
                                "text", "项目总投资 1.2 亿元。"),
                        Map.of());

        assertThat(output).containsEntry("indexed", true)
                .containsEntry("docId", 5L)
                .containsEntry("chunkCount", 18)
                .containsEntry("indexMethod", "KEYWORD");
    }

    @Test
    @DisplayName("项目知识库节点：首次创建项目库并输出库标识")
    void projectKbCreatesLib() {
        BizKbLib lib = new BizKbLib();
        lib.setId(31L);
        lib.setName("雨污分流改造工程-项目知识库");
        lib.setScope("PROJECT");
        lib.setProjectId(9L);
        lib.setStatus("ENABLED");
        lib.setFileCount(0);
        lib.setChunkCount(0);
        when(kbService.ensureProjectLib(9L, null)).thenReturn(new KbService.ProjectLibResult(lib, true));

        Map<String, Object> output = new ProjectKbNodeHandler(kbService)
                .handle(node(WorkflowNodeTypes.KB), Map.of("projectId", 9), Map.of());

        assertThat(output).containsEntry("libId", 31L)
                .containsEntry("libName", "雨污分流改造工程-项目知识库")
                .containsEntry("libScope", "PROJECT")
                .containsEntry("libCreated", true)
                .containsEntry("degraded", false);
        assertThat(output.get("message")).asString().contains("已创建项目知识库");
    }

    @Test
    @DisplayName("项目知识库节点：缺少项目标识时降级且不创建库")
    void projectKbSkipsWithoutProject() {
        Map<String, Object> output = new ProjectKbNodeHandler(kbService)
                .handle(node(WorkflowNodeTypes.KB), Map.of(), Map.of());

        assertThat(output).containsEntry("libCreated", false).containsEntry("degraded", true);
        assertThat(output.get("message")).asString().contains("缺少 projectId");
        verify(kbService, never()).ensureProjectLib(any(), any());
    }

    @Test
    @DisplayName("项目知识库节点：库准备失败时如实标注原因")
    void projectKbReportsFailure() {
        when(kbService.ensureProjectLib(9L, "专项债券材料库"))
                .thenThrow(new BizException("项目不存在，无法准备项目知识库：9"));

        Map<String, Object> output = new ProjectKbNodeHandler(kbService)
                .handle(node(WorkflowNodeTypes.KB, Map.of("libName", "专项债券材料库")),
                        Map.of("projectId", 9), Map.of());

        assertThat(output).containsEntry("libCreated", false).containsEntry("degraded", true);
        assertThat(output.get("message")).asString().contains("项目知识库准备失败");
    }

    @Test
    @DisplayName("知识检索节点：缺少查询内容时降级且不发起检索")
    void ragQueryDegradesWithoutQuery() {
        Map<String, Object> output = new RagQueryNodeHandler(kbService)
                .handle(node(WorkflowNodeTypes.RAG_QUERY), Map.of(), Map.of());

        assertThat(output).containsEntry("hitCount", 0).containsEntry("degraded", true);
        assertThat(output.get("message")).asString().contains("缺少查询内容");
        verify(kbService, never()).search(anyString(), any(), any());
    }

    @Test
    @DisplayName("知识检索节点：返回片段与检索方式")
    void ragQueryReturnsFragments() {
        KbSearchResultVO hit = new KbSearchResultVO();
        hit.setDocName("实施方案.pdf");
        hit.setPageNo(3);
        hit.setSection("投资估算");
        hit.setContent("项目总投资 1.2 亿元，其中专项债 8000 万元。");
        hit.setScore(0.87);
        hit.setMethod(KbService.METHOD_HYBRID);
        when(kbService.search("专项债资金用途", null, 5)).thenReturn(List.of(hit));

        Map<String, Object> output = new RagQueryNodeHandler(kbService)
                .handle(node(WorkflowNodeTypes.RAG_QUERY), Map.of("query", "专项债资金用途"), Map.of());

        assertThat(output).containsEntry("hitCount", 1)
                .containsEntry("retrievalMethod", KbService.METHOD_HYBRID)
                .containsEntry("degraded", false);
        assertThat(output.get("context")).asString().contains("专项债 8000 万元");
    }

    @Test
    @DisplayName("知识检索节点：知识库不可访问时降级并给出原因")
    void ragQueryDegradesWhenLibInvisible() {
        when(kbService.search(anyString(), isNull(), anyInt()))
                .thenThrow(new BizException("无权访问该知识库"));

        Map<String, Object> output = new RagQueryNodeHandler(kbService)
                .handle(node(WorkflowNodeTypes.RAG_QUERY), Map.of("query", "专项债"), Map.of());

        assertThat(output).containsEntry("hitCount", 0).containsEntry("degraded", true);
        assertThat(output.get("message")).asString().contains("无权访问该知识库");
    }

    @Test
    @DisplayName("知识检索节点：PROJECT 范围按 projectId 检索项目库，不调用固定全局库")
    void ragQuerySearchesProjectLib() {
        BizKbLib lib = new BizKbLib();
        lib.setId(14L);
        lib.setName("合肥新桥S1线项目资料库");
        KbSearchResultVO hit = new KbSearchResultVO();
        hit.setDocName("实施方案.txt");
        hit.setContent("本项目总投资及专项债券资金用途。");
        when(kbService.searchProject(eq("合肥新桥S1线 实施方案"), eq(15L), eq(5)))
                .thenReturn(new KbService.ProjectSearchResult(lib, List.of(hit)));

        WorkflowNode node = node(WorkflowNodeTypes.RAG_QUERY,
                Map.of("knowledgeScope", "PROJECT", "knowledgeBase", "1", "topK", 5));
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("projectId", 15);
        input.put("projectName", "合肥新桥S1线");
        input.put("docName", "实施方案");

        Map<String, Object> output = new RagQueryNodeHandler(kbService).handle(node, input, Map.of());

        assertThat(output).containsEntry("knowledgeScope", "PROJECT")
                .containsEntry("knowledgeLibId", 14L)
                .containsEntry("knowledgeLibName", "合肥新桥S1线项目资料库")
                .containsEntry("hitCount", 1)
                .containsEntry("degraded", false);
        assertThat(output.get("context")).asString().contains("专项债券资金用途");
        verify(kbService, never()).search(anyString(), any(), anyInt());
    }

    @Test
    @DisplayName("知识检索节点：项目库不存在时明确降级，不回退全局检索")
    void ragQueryDoesNotFallbackWhenProjectLibMissing() {
        when(kbService.searchProject(anyString(), eq(15L), anyInt()))
                .thenReturn(new KbService.ProjectSearchResult(null, List.of()));

        WorkflowNode node = node(WorkflowNodeTypes.RAG_QUERY,
                Map.of("knowledgeScope", "PROJECT"));
        Map<String, Object> output = new RagQueryNodeHandler(kbService).handle(node,
                Map.of("projectId", 15, "projectName", "合肥新桥S1线"), Map.of());

        assertThat(output).containsEntry("knowledgeScope", "PROJECT")
                .containsEntry("hitCount", 0)
                .containsEntry("degraded", true);
        assertThat(output.get("message")).asString().contains("未绑定启用的项目知识库");
        verify(kbService, never()).search(anyString(), any(), anyInt());
    }

    @Test
    @DisplayName("指标提取节点：指标分类不存在时降级")
    void extractDegradesWhenScopeMissing() {
        when(indicatorMapper.selectOne(any())).thenReturn(null);

        Map<String, Object> output = new ExtractNodeHandler(indicatorMapper, extractService, indicatorValueService)
                .handle(node(WorkflowNodeTypes.EXTRACT, Map.of("indicatorScope", "IMPL")), Map.of(), Map.of());

        assertThat(output).containsEntry("degraded", true).containsEntry("extractMethod", "NONE");
        assertThat(output.get("message")).asString().contains("指标分类不存在");
        verify(extractService, never()).extractMany(anyList(), any(), any());
    }

    @Test
    @DisplayName("指标提取节点：全量调用提取服务并汇总取到与缺失数量")
    void extractReturnsIndicators() {
        BizIndicator indicator = new BizIndicator();
        indicator.setId(11L);
        indicator.setCode("IMPL-A04");
        indicator.setName("项目总投资");
        when(indicatorMapper.selectList(any())).thenReturn(List.of(indicator));

        IndicatorExtractService.Result ok = new IndicatorExtractService.Result();
        ok.setValue("12000");
        ok.setUnit("万元");
        ok.setFound(true);
        ok.setSourceDoc("实施方案.pdf");
        ok.setSourcePage(3);
        ok.setConfidence(new BigDecimal("0.9200"));
        ok.setMethod(IndicatorExtractService.METHOD_LLM);
        when(extractService.extractMany(anyList(), eq("项目总投资 1.2 亿元"), eq(7L)))
                .thenReturn(Map.of(11L, ok));

        Map<String, Object> input = new LinkedHashMap<>();
        input.put("projectId", 7);
        input.put("taskRunId", 9);
        input.put("roundNo", 2);
        input.put("text", "项目总投资 1.2 亿元");
        Map<String, Object> output = new ExtractNodeHandler(indicatorMapper, extractService, indicatorValueService)
                .handle(node(WorkflowNodeTypes.EXTRACT), input, Map.of());

        assertThat(output).containsEntry("indicatorCount", 1)
                .containsEntry("foundCount", 1)
                .containsEntry("missingCount", 0)
                .containsEntry("extractMethod", IndicatorExtractService.METHOD_LLM)
                .containsEntry("degraded", false)
                .containsEntry("indicatorPersisted", true)
                .containsEntry("persistedCount", 1);
        List<?> indicators = (List<?>) output.get("indicators");
        assertThat(map(indicators.get(0)))
                .containsEntry("code", "IMPL-A04")
                .containsEntry("value", "12000");
        verify(indicatorValueService).replaceRunValues(eq(9L), eq(7L), anyList());
    }

    @Test
    @DisplayName("指标提取节点：缺少上游正文时按项目库上下文检索并输出检索范围")
    void extractRetrievesProjectScopedContext() {
        BizIndicator indicator = new BizIndicator();
        indicator.setId(11L);
        indicator.setCode("IMPL-A01");
        indicator.setName("项目名称");
        when(indicatorMapper.selectList(any())).thenReturn(List.of(indicator));

        IndicatorExtractService.Context context = new IndicatorExtractService.Context(
                "合肥新桥S1线实施方案片段", "PROJECT", 14L, "项目资料库", 2, "召回 2 段");
        when(extractService.retrieveContext("合肥新桥S1线", "实施方案", 15L)).thenReturn(context);

        IndicatorExtractService.Result ok = new IndicatorExtractService.Result();
        ok.setFound(true);
        ok.setValue("合肥新桥机场S1线工程");
        when(extractService.extractMany(anyList(), eq("合肥新桥S1线实施方案片段"), eq(15L)))
                .thenReturn(Map.of(11L, ok));

        Map<String, Object> output = new ExtractNodeHandler(indicatorMapper, extractService, indicatorValueService)
                .handle(node(WorkflowNodeTypes.EXTRACT), Map.of(
                        "projectId", 15,
                        "projectName", "合肥新桥S1线",
                        "docName", "实施方案"), Map.of());

        assertThat(output).containsEntry("contextSource", "KB_RETRIEVAL")
                .containsEntry("knowledgeScope", "PROJECT")
                .containsEntry("knowledgeLibId", 14L)
                .containsEntry("knowledgeLibName", "项目资料库")
                .containsEntry("knowledgeHitCount", 2);
        verify(extractService).retrieveContext("合肥新桥S1线", "实施方案", 15L);
    }

    @Test
    @DisplayName("AI 节点：未接入模型通道时降级并给出明确原因")
    void aiNodeDegradesWithoutModel() {
        when(gateway.isConfigured()).thenReturn(false);

        Map<String, Object> output = new AiNodeHandler(gateway, kbService, new ObjectMapper())
                .handle(node(WorkflowNodeTypes.AI, Map.of("prompt", "请研判{projectName}")),
                        Map.of("projectName", "雨污分流改造工程"), Map.of());

        assertThat(output).containsEntry("degraded", true).containsEntry("content", "");
        assertThat(output.get("message")).asString().contains("未接入模型通道");
        assertThat(output).doesNotContainKey("model");
    }

    @Test
    @DisplayName("AI 节点：模型返回 JSON 时同时输出原文与结构化结果")
    void aiNodeReturnsContentAndJson() {
        when(gateway.isConfigured()).thenReturn(true);
        when(gateway.chat(eq(AiChatScene.QA), anyString(), anyString(), eq(false), isNull()))
                .thenReturn(new AiChatResult("QA", "qwen-main", "{\"conclusion\":\"通过\"}", null,
                        12, 20, 0, 32, 0, 860L));

        Map<String, Object> output = new AiNodeHandler(gateway, kbService, new ObjectMapper())
                .handle(node(WorkflowNodeTypes.AI, Map.of("prompt", "请研判{projectName}", "model", "qwen-report")),
                        Map.of("projectName", "雨污分流改造工程"), Map.of());

        assertThat(output).containsEntry("model", "qwen-main")
                .containsEntry("totalTokens", 32)
                .containsEntry("requestedModel", "qwen-report");
        assertThat(output.get("content")).asString().contains("通过");
        assertThat(map(output.get("json"))).containsEntry("conclusion", "通过");
        assertThat(output.get("message")).asString().contains("实际由 QA 场景路由");
    }

    @Test
    @DisplayName("专家研判节点：未接入模型时只返回检索片段")
    void expertReturnsRetrievalOnly() {
        KbSearchResultVO hit = new KbSearchResultVO();
        hit.setDocName("专项债管理办法.pdf");
        hit.setPageNo(2);
        hit.setContent("专项债券资金不得用于经常性支出。");
        when(gateway.isConfigured()).thenReturn(false);
        when(kbService.search(anyString(), isNull(), anyInt())).thenReturn(List.of(hit));

        Map<String, Object> output = new ExpertNodeHandler(gateway, kbService)
                .handle(node(WorkflowNodeTypes.EXPERT), Map.of("query", "资金用途是否合规"), Map.of());

        assertThat(output).containsEntry("method", ExpertNodeHandler.METHOD_RETRIEVAL_ONLY)
                .containsEntry("citationCount", 1)
                .containsEntry("opinion", "")
                .containsEntry("degraded", true);
    }

    @Test
    @DisplayName("规则节点：未绑定规则集时降级并标注未判定")
    void ruleNodeWithoutRuleSet() {
        Map<String, Object> output = new RuleNodeHandler(new RuleExpressionEngine(), ruleMapper, variableAssembler())
                .handle(node(WorkflowNodeTypes.RULE), Map.of(), Map.of());

        assertThat(output).containsEntry("conclusion", RuleNodeHandler.CONCLUSION_SKIPPED)
                .containsEntry("degraded", true)
                .containsEntry("vetoed", false);
        assertThat(output.get("message")).asString().contains("未绑定规则集");
    }

    @Test
    @DisplayName("规则节点：按指标编码@材料名注入变量并判定通过")
    void ruleNodePassesWithIndicatorVariables() {
        BizRule rule = rule("R-2026-001", EFFECTIVE, "IMPL-A04@SFA == 45300");
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule));

        Map<String, Object> output = new RuleNodeHandler(new RuleExpressionEngine(), ruleMapper, variableAssembler())
                .handle(node(WorkflowNodeTypes.RULE, Map.of("ruleSet", "R-2026-001")),
                        Map.of("indicators", List.of(Map.of(
                                "code", "IMPL-A04", "value", "45300", "sourceDoc", "SFA"))),
                        Map.of());

        assertThat(output).containsEntry("passedCount", 1)
                .containsEntry("failedCount", 0)
                .containsEntry("conclusion", RuleNodeHandler.CONCLUSION_PASS)
                .containsEntry("degraded", false);
    }

    @Test
    @DisplayName("指标提取节点：本次缺失时用历史人工修正值补齐并标记来源")
    void extractFallsBackToCorrectedIndicatorValue() {
        BizIndicator indicator = new BizIndicator();
        indicator.setId(12L);
        indicator.setCode("IMPL-A02");
        indicator.setName("业主单位");
        when(indicatorMapper.selectList(any())).thenReturn(List.of(indicator));

        IndicatorExtractService.Result missing = new IndicatorExtractService.Result();
        missing.setFound(false);
        missing.setMissingReason("材料中未检索到");
        when(extractService.extractMany(anyList(), any(), eq(7L)))
                .thenReturn(Map.of(12L, missing));

        BizIndicatorValue corrected = new BizIndicatorValue();
        corrected.setIndicatorCode("IMPL-A02");
        corrected.setValueText("寿县新桥国际产业园管委会");
        corrected.setSourceDoc("《实施方案》");
        corrected.setCorrected(1);
        when(indicatorValueService.effectiveValues(7L)).thenReturn(Map.of("IMPL-A02", corrected));

        Map<String, Object> input = new LinkedHashMap<>();
        input.put("projectId", 7);
        input.put("taskRunId", 9);
        input.put("text", "实施方案文本");
        Map<String, Object> output = new ExtractNodeHandler(indicatorMapper, extractService, indicatorValueService)
                .handle(node(WorkflowNodeTypes.EXTRACT), input, Map.of());

        assertThat(output).containsEntry("foundCount", 1)
                .containsEntry("missingCount", 0)
                .containsEntry("fallbackCount", 1);
        Map<String, Object> item = map(((List<?>) output.get("indicators")).get(0));
        assertThat(item).containsEntry("value", "寿县新桥国际产业园管委会")
                .containsEntry("valueSource", "MANUAL_CORRECTED")
                .containsEntry("corrected", true);
    }

    @Test
    @DisplayName("指标提取节点：人工修正值覆盖模型本次错误提取")
    void extractOverridesModelValueWithCorrectedValue() {
        BizIndicator indicator = new BizIndicator();
        indicator.setId(13L);
        indicator.setCode("IMPL-A01");
        indicator.setName("项目名称");
        when(indicatorMapper.selectList(any())).thenReturn(List.of(indicator));

        IndicatorExtractService.Result extracted = new IndicatorExtractService.Result();
        extracted.setFound(true);
        extracted.setValue("城东产业园区基础设施建设项目");
        extracted.setSourceDoc("《实施方案》");
        when(extractService.extractMany(anyList(), any(), eq(15L)))
                .thenReturn(Map.of(13L, extracted));

        BizIndicatorValue corrected = new BizIndicatorValue();
        corrected.setIndicatorCode("IMPL-A01");
        corrected.setValueText("合肥新桥机场S1线工程（寿县建设段）");
        corrected.setSourceDoc("《实施方案》");
        corrected.setCorrected(1);
        when(indicatorValueService.effectiveValues(15L)).thenReturn(Map.of("IMPL-A01", corrected));

        Map<String, Object> input = new LinkedHashMap<>();
        input.put("projectId", 15);
        input.put("taskRunId", 22);
        input.put("text", "实施方案文本");
        Map<String, Object> output = new ExtractNodeHandler(indicatorMapper, extractService, indicatorValueService)
                .handle(node(WorkflowNodeTypes.EXTRACT), input, Map.of());

        assertThat(output).containsEntry("correctedOverrideCount", 1);
        Map<String, Object> item = map(((List<?>) output.get("indicators")).get(0));
        assertThat(item).containsEntry("value", "合肥新桥机场S1线工程（寿县建设段）")
                .containsEntry("valueSource", "MANUAL_CORRECTED_OVERRIDE")
                .containsEntry("override", true);
    }

    @Test
    @DisplayName("规则节点：中文材料名按指标分类归一为 SFA 变量后缀")
    void ruleNodeMapsChineseDocNameToSfaCode() {
        BizRule rule = rule("R-2026-063", EFFECTIVE, "IMPL-A01@SFA == \"合肥新桥S1线\"");
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule));

        Map<String,Object> indicator = new LinkedHashMap<>();
        indicator.put("code", "IMPL-A01");
        indicator.put("value", "合肥新桥S1线");
        indicator.put("sourceDoc", "《实施方案》");
        indicator.put("category", "IMPL");
        Map<String,Object> output = new RuleNodeHandler(new RuleExpressionEngine(), ruleMapper, variableAssembler())
                .handle(node(WorkflowNodeTypes.RULE, Map.of("ruleSet", "R-2026-063")),
                        Map.of("indicators", List.of(indicator)), Map.of());

        assertThat(output).containsEntry("passedCount", 1)
                .containsEntry("insufficientCount", 0);
    }

    @Test
    @DisplayName("规则节点：未提取的财务指标回落到指标值表并映射 CPB")
    void ruleNodeUsesPersistedIndicatorValueAsFallback() {
        BizRule rule = rule("R-2026-018", EFFECTIVE, "FIN-B10@CPB >= 1.2");
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule));

        BizIndicator meta = new BizIndicator();
        meta.setCode("FIN-B10");
        meta.setCategory("FIN");
        when(indicatorMapper.selectList(any())).thenReturn(List.of(meta));

        BizIndicatorValue value = new BizIndicatorValue();
        value.setIndicatorCode("FIN-B10");
        value.setValueText("1.61");
        value.setSourceDoc("《财务评价报告》");
        value.setCorrected(1);
        when(indicatorValueMapper.selectList(any())).thenReturn(List.of(value));

        Map<String,Object> output = new RuleNodeHandler(new RuleExpressionEngine(), ruleMapper, variableAssembler())
                .handle(node(WorkflowNodeTypes.RULE, Map.of("ruleSet", "R-2026-018")),
                        Map.of("projectId", 15), Map.of());

        assertThat(output).containsEntry("passedCount", 1)
                .containsEntry("insufficientCount", 0);
    }

    @Test
    @DisplayName("规则节点：UNIT 系统填报指标从项目主数据补齐")
    void ruleNodeLoadsUnitFieldFromProject() {
        BizRule rule = rule("R-2026-063", EFFECTIVE, "EQ(IMPL-A01@SFA, UNIT-D01@UNIT)");
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule));

        BizIndicator implMeta = new BizIndicator();
        implMeta.setCode("IMPL-A01");
        implMeta.setCategory("IMPL");
        BizIndicator unitMeta = new BizIndicator();
        unitMeta.setCode("UNIT-D01");
        unitMeta.setCategory("UNIT");
        unitMeta.setFieldName("t_project_name");
        when(indicatorMapper.selectList(any())).thenReturn(List.of(implMeta, unitMeta));

        BizProject project = new BizProject();
        project.setId(15L);
        project.setProjectName("合肥新桥S1线");
        when(projectMapper.selectById(15L)).thenReturn(project);

        Map<String,Object> indicator = new LinkedHashMap<>();
        indicator.put("code", "IMPL-A01");
        indicator.put("value", "合肥新桥S1线");
        indicator.put("sourceDoc", "《实施方案》");
        indicator.put("category", "IMPL");
        Map<String,Object> output = new RuleNodeHandler(new RuleExpressionEngine(), ruleMapper, variableAssembler())
                .handle(node(WorkflowNodeTypes.RULE, Map.of("ruleSet", "R-2026-063")),
                        Map.of("projectId", 15, "indicators", List.of(indicator)), Map.of());

        assertThat(output).containsEntry("passedCount", 1)
                .containsEntry("insufficientCount", 0);
    }

    @Test
    @DisplayName("规则节点：UNIT-002 总投资从项目一户式档案补齐")
    void ruleNodeLoadsInvestmentFromProjectArchive() {
        BizRule rule = rule("R-2026-012", EFFECTIVE, "AMOUNT_EQ(IMPL-003@SFA, UNIT-002@UNIT)");
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule));

        BizIndicator implMeta = new BizIndicator();
        implMeta.setCode("IMPL-003");
        implMeta.setCategory("IMPL");
        BizIndicator unitMeta = new BizIndicator();
        unitMeta.setCode("UNIT-002");
        unitMeta.setCategory("UNIT");
        unitMeta.setFieldName("invest_amount");
        when(indicatorMapper.selectList(any())).thenReturn(List.of(implMeta, unitMeta));

        BizProject project = new BizProject();
        project.setId(15L);
        when(projectMapper.selectById(15L)).thenReturn(project);

        BizProjectArchive archive = new BizProjectArchive();
        archive.setProjectId(15L);
        archive.setInvestAmount(new BigDecimal("401328.44"));
        when(projectArchiveMapper.selectById(15L)).thenReturn(archive);

        Map<String, Object> indicator = new LinkedHashMap<>();
        indicator.put("code", "IMPL-003");
        indicator.put("value", "401328.44");
        indicator.put("sourceDoc", "《实施方案》");
        indicator.put("category", "IMPL");

        Map<String, Object> output = new RuleNodeHandler(new RuleExpressionEngine(), ruleMapper, variableAssembler())
                .handle(node(WorkflowNodeTypes.RULE, Map.of("ruleSet", "R-2026-012")),
                        Map.of("projectId", 15, "indicators", List.of(indicator)), Map.of());

        assertThat(output).containsEntry("passedCount", 1)
                .containsEntry("insufficientCount", 0);
    }

    @Test
    @DisplayName("规则节点：材料规则结果携带逐文件核验明细和定位文件")
    void ruleNodeAppendsMaterialEvidence() {
        String expression = "MAT_PRESENT@SFA = 1 AND MAT_FORMAT_OK@SFA = 1 AND MAT_NAME_OK@SFA = 1 "
                + "AND MAT_FIRST_KEYWORD_OK@SFA = 1 AND MAT_FIRST_SEAL_COUNT@SFA >= 1 "
                + "AND MAT_TEXT_LENGTH@SFA > 0 AND MAT_DUPLICATE_OK@SFA = 1";
        BizRule rule = rule("R-2026-021", EFFECTIVE, expression);
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule));
        when(projectFileMapper.selectList(any())).thenReturn(List.of());

        BizParseTask task = new BizParseTask();
        task.setFileName("实施方案.pdf");
        task.setDocType("IMPLEMENT_PLAN");
        task.setStatus(BizParseTask.STATUS_SUCCESS);
        task.setParseMethod(BizParseTask.METHOD_REAL);
        task.setResultJson("""
                {"text":"项目实施方案正文","blocks":[{"page":1,"text":"项目实施方案"}],
                 "seals":[{"page":1}],"sealStatus":"CONFIGURED"}
                """);
        when(parseTaskMapper.selectList(any())).thenReturn(List.of(task));

        Map<String, Object> output = new RuleNodeHandler(new RuleExpressionEngine(), ruleMapper, variableAssembler())
                .handle(node(WorkflowNodeTypes.RULE, Map.of("ruleSet", "R-2026-021")),
                        Map.of("projectId", 1), Map.of());

        assertThat(output).containsEntry("passedCount", 1);
        @SuppressWarnings("unchecked")
        Map<String, Object> item = (Map<String, Object>) ((List<?>) output.get("rules")).get(0);
        assertThat(item.get("message").toString())
                .contains("核验明细")
                .contains("首页印章 1 枚")
                .containsOnlyOnce("文件名关键字符合");
        assertThat(item).containsEntry("locationFile", "实施方案.pdf");
    }

    @Test
    @DisplayName("规则节点：一致性规则不追加材料核验明细")
    void consistencyRuleDoesNotAppendMaterialEvidence() {
        String expression = "TEXT_SIMILAR(IMPL-A01@SFA, UNIT-D01@UNIT, 0.90)";
        BizRule rule = rule("R-2026-063", EFFECTIVE, expression);
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule));

        BizIndicator implMeta = new BizIndicator();
        implMeta.setCode("IMPL-A01");
        implMeta.setCategory("IMPL");
        BizIndicator unitMeta = new BizIndicator();
        unitMeta.setCode("UNIT-D01");
        unitMeta.setCategory("UNIT");
        unitMeta.setFieldName("projectName");
        when(indicatorMapper.selectList(any())).thenReturn(List.of(implMeta, unitMeta));

        BizProject project = new BizProject();
        project.setId(1L);
        project.setProjectName("测试项目");
        when(projectMapper.selectById(1L)).thenReturn(project);
        when(projectFileMapper.selectList(any())).thenReturn(List.of());

        BizParseTask task = new BizParseTask();
        task.setFileName("实施方案.pdf");
        task.setStatus(BizParseTask.STATUS_SUCCESS);
        task.setParseMethod(BizParseTask.METHOD_REAL);
        task.setResultJson("""
                {"text":"测试项目实施方案","blocks":[{"page":1,"text":"测试项目实施方案"}],
                 "seals":[{"page":1}],"sealStatus":"CONFIGURED"}
                """);
        when(parseTaskMapper.selectList(any())).thenReturn(List.of(task));

        Map<String, Object> indicator = new LinkedHashMap<>();
        indicator.put("code", "IMPL-A01");
        indicator.put("value", "测试项目");
        indicator.put("sourceDoc", "《实施方案》");
        indicator.put("category", "IMPL");

        Map<String, Object> output = new RuleNodeHandler(new RuleExpressionEngine(), ruleMapper, variableAssembler())
                .handle(node(WorkflowNodeTypes.RULE, Map.of("ruleSet", "R-2026-063")),
                        Map.of("projectId", 1, "indicators", List.of(indicator)), Map.of());

        assertThat(output).containsEntry("passedCount", 1);
        @SuppressWarnings("unchecked")
        Map<String, Object> item = (Map<String, Object>) ((List<?>) output.get("rules")).get(0);
        assertThat(item.get("message").toString()).doesNotContain("材料核验");
        assertThat(item).doesNotContainKey("locationFile");
    }

    @Test
    @DisplayName("规则节点：判定不通过且配置一票否决时输出 VETO")
    void ruleNodeAppliesVeto() {
        BizRule rule = rule("R-2026-002", EFFECTIVE, "IMPL-A04@SFA < 100");
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule));

        Map<String, Object> output = new RuleNodeHandler(new RuleExpressionEngine(), ruleMapper, variableAssembler())
                .handle(node(WorkflowNodeTypes.RULE, Map.of("ruleSet", "R-2026-002", "veto", true)),
                        Map.of("indicators", List.of(Map.of(
                                "code", "IMPL-A04", "value", "45300", "sourceDoc", "SFA"))),
                        Map.of());

        assertThat(output).containsEntry("failedCount", 1)
                .containsEntry("vetoed", true)
                .containsEntry("conclusion", RuleNodeHandler.CONCLUSION_VETO);
    }

    @Test
    @DisplayName("规则节点：变量缺失时标注依据不足")
    void ruleNodeMarksInsufficient() {
        BizRule rule = rule("R-2026-003", EFFECTIVE, "IMPL-A09@SFA == 1");
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule));

        Map<String, Object> output = new RuleNodeHandler(new RuleExpressionEngine(), ruleMapper, variableAssembler())
                .handle(node(WorkflowNodeTypes.RULE, Map.of("ruleSet", "R-2026-003")), Map.of(), Map.of());

        assertThat(output).containsEntry("insufficientCount", 1)
                .containsEntry("conclusion", RuleNodeHandler.CONCLUSION_INSUFFICIENT)
                .containsEntry("degraded", false);
    }

    @Test
    @DisplayName("结果聚合节点：一票否决分支判定为高风险")
    void aggNodeRaisesHighRiskOnVeto() {
        Map<String, Object> ruleBranch = Map.of("nodeType", "rule", "vetoed", true, "conclusion", "VETO",
                "failedCount", 1, "degraded", false);
        Map<String, Object> output = new AggNodeHandler()
                .handle(node(WorkflowNodeTypes.AGG),
                        Map.of("branches", List.of(branch("n2", ruleBranch), branch("n3", Map.of("hitCount", 3)))),
                        Map.of());

        assertThat(output).containsEntry("branchCount", 2)
                .containsEntry("vetoed", true)
                .containsEntry("riskLevel", AggNodeHandler.RISK_HIGH);
        assertThat(output.get("riskBasis")).asString().contains("一票否决");
    }

    @Test
    @DisplayName("结果聚合节点：规则全部通过且无缺失时判定为低风险")
    void aggNodeReturnsLowRisk() {
        Map<String, Object> output = new AggNodeHandler()
                .handle(node(WorkflowNodeTypes.AGG),
                        Map.of("branches", List.of(
                                branch("n2", Map.of("nodeType", "rule", "conclusion", "PASS", "passedCount", 3)),
                                branch("n3", Map.of("nodeType", "rule", "conclusion", "PASS", "passedCount", 2)))),
                        Map.of());

        assertThat(output).containsEntry("riskLevel", AggNodeHandler.RISK_LOW)
                .containsEntry("vetoed", false);
        // 无提取分支且上游未提供缺口时，不能声称“未出现指标缺失”
        assertThat(output.get("riskBasis")).asString().contains("未统计指标缺口");
    }

    @Test
    @DisplayName("结果聚合节点：无提取分支时按上游 missingCount 判定为中风险")
    void aggNodeUsesUpstreamMissingCountWithoutExtractBranch() {
        Map<String, Object> output = new AggNodeHandler()
                .handle(node(WorkflowNodeTypes.AGG),
                        Map.of("branches", List.of(
                                        branch("n2", Map.of("nodeType", "rule", "conclusion", "PASS", "passedCount", 2)),
                                        branch("n3", Map.of("nodeType", "ai", "conclusion", "PASS")),
                                        branch("n4", Map.of("nodeType", "expert", "conclusion", "PASS"))),
                                "missingCount", 3, "foundCount", 4, "indicators", List.of()),
                        Map.of());

        assertThat(output).containsEntry("riskLevel", AggNodeHandler.RISK_MEDIUM);
        assertThat(output.get("riskBasis")).asString().contains("上游指标缺失 3 项");
    }

    @Test
    @DisplayName("结果聚合节点：上游缺口为 0 时保持低风险并给出无缺失结论")
    void aggNodeKeepsLowRiskWhenUpstreamGapIsZero() {
        Map<String, Object> output = new AggNodeHandler()
                .handle(node(WorkflowNodeTypes.AGG),
                        Map.of("branches", List.of(
                                        branch("n2", Map.of("nodeType", "rule", "conclusion", "PASS", "passedCount", 2))),
                                "missingCount", 0),
                        Map.of());

        assertThat(output).containsEntry("riskLevel", AggNodeHandler.RISK_LOW);
        assertThat(output.get("riskBasis")).asString().contains("未出现指标缺失");
    }

    @Test
    @DisplayName("结果聚合节点：分支透传的计数不重复累加，只按分支自身口径汇总")
    void aggNodeIgnoresInheritedCounts() {
        Map<String, Object> extractBranch = Map.of("nodeType", "extract", "missingCount", 3,
                "indicatorCount", 7, "foundCount", 4);
        Map<String, Object> ruleBranch = Map.of("nodeType", "rule", "conclusion", "PASS",
                "passedCount", 1, "missingCount", 3);

        Map<String, Object> output = new AggNodeHandler()
                .handle(node(WorkflowNodeTypes.AGG),
                        Map.of("branches", List.of(branch("n6", extractBranch), branch("n7", ruleBranch))),
                        Map.of());

        assertThat(output).containsEntry("riskLevel", AggNodeHandler.RISK_MEDIUM)
                .doesNotContainKey("passedCount");
        assertThat(output.get("riskBasis")).asString().contains("指标缺失 3 项");
    }

    @Test
    @DisplayName("回输节点：输出报告请求标记但不伪造报告文件")
    void outputNodeBuildsReportRequest() {
        Map<String, Object> output = new OutputNodeHandler()
                .handle(node(WorkflowNodeTypes.OUTPUT),
                        Map.of("projectId", 7, "projectName", "雨污分流改造工程",
                                "riskLevel", "HIGH", "vetoed", true),
                        Map.of("workflowName", "材料审核流程"));

        assertThat(output).containsEntry("reportEnabled", true)
                .containsEntry("reportGenerated", false)
                .containsEntry("conclusionEnabled", true);
        assertThat(map(output.get("reportRequest")))
                .containsEntry("reportType", "AUDIT_REPORT")
                .containsEntry("status", "PENDING");
        assertThat(map(output.get("conclusion")))
                .containsEntry("projectName", "雨污分流改造工程")
                .containsEntry("riskLevel", "HIGH");
        // 项目结论输出：任务按项目逐个触发时依赖该数组回写执行明细
        List<?> projects = (List<?>) output.get("projects");
        assertThat(projects).hasSize(1);
        assertThat(map(projects.get(0)))
                .containsEntry("projectId", 7L)
                .containsEntry("projectName", "雨污分流改造工程")
                .containsEntry("status", "FAIL")
                .containsEntry("riskLevel", "HIGH")
                .containsEntry("vetoed", true);
    }

    @Test
    @DisplayName("输出节点：无项目时不出结论数组，显式结论优先于风险等级")
    void shouldEmitProjectConclusions() {
        Map<String, Object> withoutProject = new OutputNodeHandler()
                .handle(node(WorkflowNodeTypes.OUTPUT), Map.of("riskLevel", "HIGH"), Map.of());
        assertThat(withoutProject).doesNotContainKey("projects");

        Map<String, Object> explicit = new OutputNodeHandler()
                .handle(node(WorkflowNodeTypes.OUTPUT),
                        Map.of("projectId", 8, "projectStatus", "PASS", "riskLevel", "HIGH"), Map.of());
        assertThat(map(((List<?>) explicit.get("projects")).get(0)))
                .containsEntry("projectId", 8L)
                .containsEntry("status", "PASS");
    }

    // ============================================================
    // 测试数据
    // ============================================================
    private static final String EFFECTIVE = BizRule.STATUS_EFFECTIVE;

    private RuleVariableAssembler variableAssembler() {
        MaterialEvidenceResolver materialEvidenceResolver = new MaterialEvidenceResolver(
                parseTaskMapper, projectFileMapper, new ObjectMapper());
        org.mockito.Mockito.lenient().when(complianceResolver.resolve(any())).thenReturn(Map.of());
        org.mockito.Mockito.lenient().when(budgetEvidenceResolver.resolve(any())).thenReturn(Map.of());
        org.mockito.Mockito.lenient().when(costEvidenceResolver.resolve(any())).thenReturn(Map.of());
        org.mockito.Mockito.lenient().when(revenueEvidenceResolver.resolve(any())).thenReturn(Map.of());
        CurrentIssueEvidenceResolver currentIssueEvidenceResolver =
                org.mockito.Mockito.mock(CurrentIssueEvidenceResolver.class);
        org.mockito.Mockito.lenient().when(currentIssueEvidenceResolver.resolve(any())).thenReturn(Map.of());
        return new RuleVariableAssembler(dictItemMapper, indicatorValueMapper, indicatorMapper,
                projectMapper, projectArchiveMapper, materialEvidenceResolver, complianceResolver,
                budgetEvidenceResolver, costEvidenceResolver, revenueEvidenceResolver,
                currentIssueEvidenceResolver);
    }

    private WorkflowNode node(String type) {
        return node(type, Map.of());
    }

    private WorkflowNode node(String type, Map<String, Object> config) {
        WorkflowNode node = new WorkflowNode();
        node.setId("n1");
        node.setType(type);
        node.setName("测试节点");
        node.setConfig(new LinkedHashMap<>(config));
        return node;
    }

    private BizRule rule(String code, String status, String expression) {
        BizRule rule = new BizRule();
        rule.setId(1L);
        rule.setCode(code);
        rule.setName(code);
        rule.setStatus(status);
        rule.setExpression(expression);
        rule.setRuleType(BizRule.TYPE_CODE);
        return rule;
    }

    private Map<String, Object> branch(String from, Map<String, Object> output) {
        Map<String, Object> branch = new LinkedHashMap<>();
        branch.put("from", from);
        branch.put("output", output);
        return branch;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> map(Object value) {
        return (Map<String, Object>) value;
    }
}
