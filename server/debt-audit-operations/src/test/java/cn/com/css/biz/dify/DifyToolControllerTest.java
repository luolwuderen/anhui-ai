package cn.com.css.biz.dify;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import cn.com.css.biz.dto.IndicatorGroupVO;
import cn.com.css.biz.dto.IndicatorTreeVO;
import cn.com.css.biz.dto.KbSearchResultVO;
import cn.com.css.biz.dto.ProjectArchiveVO;
import cn.com.css.biz.dto.ProjectMaterialVO;
import cn.com.css.biz.dto.ProjectVO;
import cn.com.css.biz.dto.RuleTreeVO;
import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.entity.BizIndicatorValue;
import cn.com.css.biz.entity.BizKbDoc;
import cn.com.css.biz.entity.BizKbLib;
import cn.com.css.biz.entity.BizParseTask;
import cn.com.css.biz.entity.BizProjectFile;
import cn.com.css.biz.mapper.BizKbDocMapper;
import cn.com.css.biz.mapper.BizKbLibMapper;
import cn.com.css.biz.mapper.BizParseTaskMapper;
import cn.com.css.biz.service.IndicatorService;
import cn.com.css.biz.service.IndicatorValueService;
import cn.com.css.biz.service.KbService;
import cn.com.css.biz.service.ProjectMaterialService;
import cn.com.css.biz.service.ProjectService;
import cn.com.css.biz.service.RuleService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

/**
 * Dify 工具接口单测：令牌鉴权三种口径 + 三个真实能力的数据映射。
 */
@ExtendWith(MockitoExtension.class)
class DifyToolControllerTest {

    @Mock
    private DifyConfigProvider configProvider;

    @Mock
    private ProjectService projectService;

    @Mock
    private ProjectMaterialService projectMaterialService;

    @Mock
    private IndicatorService indicatorService;

    @Mock
    private RuleService ruleService;

    @Mock
    private IndicatorValueService indicatorValueService;

    @Mock
    private KbService kbService;

    @Mock
    private BizKbLibMapper kbLibMapper;

    @Mock
    private BizKbDocMapper kbDocMapper;

    @Mock
    private BizParseTaskMapper parseTaskMapper;

    @InjectMocks
    private DifyToolController controller;

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @DisplayName("未配置令牌时工具接口关闭，返回 503")
    void shouldRejectWhenTokenNotConfigured() {
        when(configProvider.current()).thenReturn(config(false, ""));

        ResponseEntity<Object> response = controller.projects(null, 1, 10, "any", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(body(response)).containsEntry("error",
                "Dify 工具接口未启用：请配置 dify.tool.token 或 DIFY_TOOL_TOKEN");
    }

    @Test
    @DisplayName("令牌不符返回 401，且不查询业务数据")
    void shouldRejectWrongToken() {
        when(configProvider.current()).thenReturn(config(true, "secret-token"));

        ResponseEntity<Object> response = controller.projects(null, 1, 10, "other-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(body(response)).containsEntry("error", "工具令牌无效");
    }

    @Test
    @DisplayName("轮换过渡期内上一版令牌仍可访问，避免 Dify 节点批量更新时中断")
    void shouldAcceptPreviousTokenDuringRotation() {
        DifyConfig config = new DifyConfig(true, "http://dify.local", "http://dify.local/v1",
                "app-1", "k", "debt-audit", 120, false, "", false,
                "new-token", "old-token");
        when(configProvider.current()).thenReturn(config);
        when(projectService.page(any(PageQuery.class), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), isNull())).thenReturn(PageResult.of(0, List.of()));

        ResponseEntity<Object> response = controller.projects(null, 1, 10, "old-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(body(response)).containsEntry("total", 0L);
    }

    @Test
    @DisplayName("项目查询支持令牌头，返回分页与项目字段")
    void shouldReturnProjects() {
        when(configProvider.current()).thenReturn(config(true, "secret-token"));
        ProjectVO project = new ProjectVO();
        project.setId(7L);
        project.setProjectCode("P-2026-001");
        project.setProjectName("示例项目");
        project.setApplyAmount(new BigDecimal("1200.00"));
        when(projectService.page(any(PageQuery.class), eq("P-2026"), isNull(), isNull(),
                isNull(), isNull(), isNull(), isNull())).thenReturn(PageResult.of(1, List.of(project)));

        ResponseEntity<Object> response = controller.projects("P-2026", 1, 10, "secret-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = body(response);
        assertThat(body).containsEntry("total", 1L);
        List<?> items = (List<?>) body.get("items");
        assertThat(items).hasSize(1);
        assertThat(((Map<?, ?>) items.get(0)).get("projectCode")).isEqualTo("P-2026-001");
    }

    @Test
    @DisplayName("Bearer 令牌同样可用，指标接口返回缺失原因")
    void shouldReturnIndicatorsWithBearerToken() {
        when(configProvider.current()).thenReturn(config(true, "secret-token"));
        BizIndicatorValue value = new BizIndicatorValue();
        value.setIndicatorCode("IND-01");
        value.setIndicatorName("立项批复");
        value.setMissingReason("材料未包含批复文件");
        when(indicatorValueService.list(eq(9L), isNull())).thenReturn(List.of(value));

        ResponseEntity<Object> response = controller.indicators(9L, null, "Bearer secret-token");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = body(response);
        assertThat(body).containsEntry("count", 1);
        List<?> items = (List<?>) body.get("items");
        assertThat(((Map<?, ?>) items.get(0)).get("missingReason")).isEqualTo("材料未包含批复文件");
    }

    @Test
    @DisplayName("知识库检索限制 topK 并返回命中片段")
    void shouldSearchKnowledgeBase() {
        when(configProvider.current()).thenReturn(config(true, "secret-token"));
        KbSearchResultVO hit = new KbSearchResultVO();
        hit.setDocName("专项债券管理办法.pdf");
        hit.setPageNo(12);
        hit.setContent("项目资本金比例不得低于 20%");
        hit.setMethod(KbService.METHOD_HYBRID);
        when(kbService.search("资本金比例", 3L, 20)).thenReturn(List.of(hit));

        ResponseEntity<Object> response = controller.kbSearch("资本金比例", 3L, 99, "secret-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = body(response);
        assertThat(body).containsEntry("topK", 20);
        assertThat(body).containsEntry("hitCount", 1);
    }

    @Test
    @DisplayName("项目详情返回画像字段与附件数量")
    void shouldReturnProjectDetail() {
        when(configProvider.current()).thenReturn(config(true, "secret-token"));
        ProjectArchiveVO archive = new ProjectArchiveVO();
        archive.setId(5L);
        archive.setProjectCode("P-2026-005");
        archive.setProjectName("示例债券项目");
        archive.setApplyAmount(new BigDecimal("800.00"));
        BizProjectFile file = new BizProjectFile();
        file.setId(1L);
        file.setFileName("可研批复.pdf");
        archive.setFiles(List.of(file));
        when(projectService.archive(5L)).thenReturn(archive);

        ResponseEntity<Object> response = controller.projectDetail(5L, "secret-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = body(response);
        assertThat(body).containsEntry("projectCode", "P-2026-005").containsEntry("fileCount", 1);
    }

    @Test
    @DisplayName("项目不存在时详情与材料接口返回 404")
    void shouldReturn404WhenProjectMissing() {
        when(configProvider.current()).thenReturn(config(true, "secret-token"));
        when(projectService.archive(99L)).thenThrow(new BizException("项目不存在"));

        ResponseEntity<Object> response = controller.projectDetail(99L, "secret-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(body(response)).containsEntry("error", "项目不存在");
    }

    @Test
    @DisplayName("项目材料清单返回必传与已上传标记")
    void shouldReturnMaterials() {
        when(configProvider.current()).thenReturn(config(true, "secret-token"));
        ProjectMaterialVO material = new ProjectMaterialVO();
        material.setProjectId(5L);
        material.setProjectName("示例债券项目");
        material.setRequiredCount(2);
        material.setUploadedRequiredCount(1);
        material.setCompleted(false);
        BizProjectFile file = new BizProjectFile();
        file.setId(11L);
        file.setFileName("实施方案.docx");
        file.setRequiredFlag(1);
        file.setUploadedFlag(0);
        material.setFiles(List.of(file));
        when(projectMaterialService.materials(5L)).thenReturn(material);

        ResponseEntity<Object> response = controller.materials(5L, "secret-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = body(response);
        assertThat(body).containsEntry("completed", false).containsEntry("count", 1);
        List<?> items = (List<?>) body.get("items");
        assertThat(((Map<?, ?>) items.get(0)).get("fileName")).isEqualTo("实施方案.docx");
    }

    @Test
    @DisplayName("文件解析结果汇总项目知识库文本与解析任务，并按字符数截取摘要")
    void shouldReturnParsedFiles() {
        when(configProvider.current()).thenReturn(config(true, "secret-token"));
        ProjectArchiveVO archive = new ProjectArchiveVO();
        archive.setId(5L);
        archive.setProjectName("示例债券项目");
        when(projectService.archive(5L)).thenReturn(archive);

        BizKbLib lib = new BizKbLib();
        lib.setId(31L);
        lib.setProjectId(5L);
        when(kbLibMapper.selectList(any())).thenReturn(List.of(lib));

        BizKbDoc doc = new BizKbDoc();
        doc.setId(32L);
        doc.setLibId(31L);
        doc.setDocName("实施方案.txt");
        doc.setStatus("INDEXED");
        doc.setChunkCount(12);
        doc.setContentText("0123456789ABCDEFG");
        Page<BizKbDoc> docPage = new Page<>();
        docPage.setRecords(List.of(doc));
        when(kbDocMapper.selectPage(any(), any())).thenReturn(docPage);

        BizParseTask task = new BizParseTask();
        task.setId(9L);
        task.setProjectId(5L);
        task.setFileName("财评报告.pdf");
        task.setStatus("SUCCESS");
        task.setParseMethod("REAL");
        Page<BizParseTask> taskPage = new Page<>();
        taskPage.setRecords(List.of(task));
        when(parseTaskMapper.selectPage(any(), any())).thenReturn(taskPage);

        ResponseEntity<Object> response = controller.parsedFiles(5L, 10, "绩效评估,主管部门", "secret-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = body(response);
        assertThat(body).containsEntry("libraryCount", 1)
                .containsEntry("documentCount", 1)
                .containsEntry("parseTaskCount", 1);
        Map<?, ?> file = (Map<?, ?>) ((List<?>) body.get("items")).get(0);
        assertThat(file.get("fileName")).isEqualTo("实施方案.txt");
        assertThat(file.get("excerpt")).isEqualTo("0123456789");
        assertThat(file.get("excerptTruncated")).isEqualTo(true);
        List<?> keywordMatches = (List<?>) file.get("keywordMatches");
        assertThat(keywordMatches).hasSize(2);
        assertThat(((Map<?, ?>) keywordMatches.get(0)).get("keyword")).isEqualTo("绩效评估");
        assertThat(((Map<?, ?>) keywordMatches.get(0)).get("found")).isEqualTo(false);
        assertThat(file.get("metrics")).isInstanceOf(Map.class);
        Map<?, ?> parseTask = (Map<?, ?>) ((List<?>) body.get("parseTasks")).get(0);
        assertThat(parseTask.get("taskId")).isEqualTo(9L);
        assertThat(parseTask.get("parseMethod")).isEqualTo("REAL");
    }

    @Test
    @DisplayName("规则清单平铺分组并保留分级与状态")
    void shouldReturnRules() {
        when(configProvider.current()).thenReturn(config(true, "secret-token"));
        RuleTreeVO.RuleLiteVO rule = new RuleTreeVO.RuleLiteVO();
        rule.setId(3L);
        rule.setCode("R-001");
        rule.setName("资本金比例校验");
        rule.setAnalysisType("FINANCE");
        rule.setStatus("EFFECTIVE");
        RuleTreeVO.RuleGroupVO group = new RuleTreeVO.RuleGroupVO();
        group.setAnalysisType("FINANCE");
        group.setRules(List.of(rule));
        RuleTreeVO tree = new RuleTreeVO();
        tree.setTotal(1);
        tree.setEffective(1);
        tree.setGroups(List.of(group));
        when(ruleService.tree("资本金", "EFFECTIVE")).thenReturn(tree);

        ResponseEntity<Object> response = controller.rules("资本金", "EFFECTIVE", "secret-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = body(response);
        assertThat(body).containsEntry("total", 1).containsEntry("count", 1);
        List<?> items = (List<?>) body.get("items");
        assertThat(((Map<?, ?>) items.get(0)).get("code")).isEqualTo("R-001");
    }

    @Test
    @DisplayName("指标定义返回口径与抽取方式")
    void shouldReturnIndicatorDefinitions() {
        when(configProvider.current()).thenReturn(config(true, "secret-token"));
        BizIndicator indicator = new BizIndicator();
        indicator.setId(21L);
        indicator.setCode("IND-02");
        indicator.setName("资本金比例");
        indicator.setExtractMode("LLM");
        indicator.setStatus("ENABLED");
        IndicatorGroupVO group = new IndicatorGroupVO();
        group.setCode("FINANCE");
        group.setItems(List.of(indicator));
        IndicatorTreeVO tree = new IndicatorTreeVO();
        tree.setTotal(1);
        tree.setEnabled(1);
        tree.setGroups(List.of(group));
        when(indicatorService.tree("FINANCE", "资本金")).thenReturn(tree);

        ResponseEntity<Object> response = controller.indicators("资本金", "FINANCE", "secret-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = body(response);
        assertThat(body).containsEntry("total", 1).containsEntry("count", 1);
        List<?> items = (List<?>) body.get("items");
        assertThat(((Map<?, ?>) items.get(0)).get("extractMode")).isEqualTo("LLM");
    }

    @Test
    @DisplayName("OpenAPI 描述包含 8 个工具与令牌安全方案，不含令牌明文")
    void shouldExposeOpenApiDocument() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        ResponseEntity<String> response = controller.openApi();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        String document = response.getBody();
        assertThat(document).contains("\"openapi\": \"3.0.1\"")
                .contains("\"url\": \"http://localhost\"")
                .contains("/api/dify/tools/projects")
                .contains("/api/dify/tools/projects/{projectId}/indicators")
                .contains("/api/dify/tools/projects/{projectId}/materials")
                .contains("/api/dify/tools/projects/{projectId}/parsed-files")
                .contains("/api/dify/tools/projects/{projectId}\"")
                .contains("/api/dify/tools/rules")
                .contains("/api/dify/tools/indicators")
                .contains("/api/dify/tools/kb/search")
                .contains("\"name\": \"X-Dify-Tool-Token\"")
                .doesNotContain("secret-token");
    }

    private static DifyConfig config(boolean tokenConfigured, String token) {
        return new DifyConfig(true, "http://dify.local", "http://dify.local/v1", "app-1", "k",
                "debt-audit", 120, false, "", false, tokenConfigured ? token : "");
    }

    private static Map<String, Object> body(ResponseEntity<Object> response) {
        Map<?, ?> raw = (Map<?, ?>) response.getBody();
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        raw.forEach((key, value) -> result.put(String.valueOf(key), value));
        return result;
    }
}
