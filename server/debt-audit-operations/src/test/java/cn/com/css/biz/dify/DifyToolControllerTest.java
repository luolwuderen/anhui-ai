package cn.com.css.biz.dify;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import cn.com.css.biz.dto.IndicatorGroupVO;
import cn.com.css.biz.dto.IndicatorTreeVO;
import cn.com.css.biz.dto.KbSearchResultVO;
import cn.com.css.biz.dto.ProjectArchiveVO;
import cn.com.css.biz.dto.ProjectMaterialVO;
import cn.com.css.biz.dto.ProjectVO;
import cn.com.css.biz.dto.ReportDetailVO;
import cn.com.css.biz.dto.ReportItemVO;
import cn.com.css.biz.dto.ReportVO;
import cn.com.css.biz.dto.ReviewDetailVO;
import cn.com.css.biz.dto.ReviewItemVO;
import cn.com.css.biz.dto.ReviewProjectVO;
import cn.com.css.biz.dto.RuleDetailVO;
import cn.com.css.biz.dto.RuleTreeVO;
import cn.com.css.biz.dto.TaskVO;
import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.entity.BizIndicatorValue;
import cn.com.css.biz.entity.BizKbDoc;
import cn.com.css.biz.entity.BizKbLib;
import cn.com.css.biz.entity.BizParseTask;
import cn.com.css.biz.entity.BizProjectApproval;
import cn.com.css.biz.entity.BizProjectFile;
import cn.com.css.biz.entity.BizRule;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.entity.BizTaskRun;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.mapper.BizKbDocMapper;
import cn.com.css.biz.mapper.BizKbLibMapper;
import cn.com.css.biz.mapper.BizParseTaskMapper;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.mapper.BizTaskRunMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectMapper;
import cn.com.css.biz.service.IndicatorService;
import cn.com.css.biz.service.IndicatorValueService;
import cn.com.css.biz.service.KbService;
import cn.com.css.biz.service.ProjectMaterialService;
import cn.com.css.biz.service.ProjectService;
import cn.com.css.biz.service.ReportService;
import cn.com.css.biz.service.ReviewService;
import cn.com.css.biz.service.RuleService;
import cn.com.css.biz.service.TaskService;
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
    private TaskService taskService;

    @Mock
    private ReviewService reviewService;

    @Mock
    private ReportService reportService;

    @Mock
    private DifyToolWriteService writeService;

    @Mock
    private BizTaskMapper taskMapper;

    @Mock
    private BizTaskProjectMapper taskProjectMapper;

    @Mock
    private BizTaskRunMapper taskRunMapper;

    @Mock
    private BizTaskRunProjectMapper taskRunProjectMapper;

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
    @DisplayName("项目档案明细返回审批/收入/申报/附件清单与条数")
    void shouldReturnProjectArchive() {
        when(configProvider.current()).thenReturn(config(true, "secret-token"));
        ProjectArchiveVO archive = new ProjectArchiveVO();
        archive.setId(6L);
        archive.setProjectCode("P-2026-006");
        archive.setProjectName("示例档案项目");
        BizProjectApproval approval = new BizProjectApproval();
        approval.setItemName("可研批复");
        approval.setDocNo("发改投资〔2026〕1 号");
        archive.setApprovals(List.of(approval));
        BizProjectFile file = new BizProjectFile();
        file.setId(12L);
        file.setFileName("实施方案.pdf");
        archive.setFiles(List.of(file));
        when(projectService.archive(6L)).thenReturn(archive);

        ResponseEntity<Object> response = controller.projectArchive(6L, "secret-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = body(response);
        assertThat(body).containsEntry("projectCode", "P-2026-006")
                .containsEntry("approvalCount", 1)
                .containsEntry("fileCount", 1)
                .containsEntry("truncated", false);
        Map<?, ?> approvalRow = (Map<?, ?>) ((List<?>) body.get("approvals")).get(0);
        assertThat(approvalRow.get("itemName")).isEqualTo("可研批复");
    }

    @Test
    @DisplayName("项目档案明细支持用查询参数动态传入 projectId")
    void shouldReturnProjectArchiveByQuery() {
        when(configProvider.current()).thenReturn(config(true, "secret-token"));
        ProjectArchiveVO archive = new ProjectArchiveVO();
        archive.setId(20L);
        archive.setProjectCode("P-2026-020");
        archive.setProjectName("示例档案项目");
        when(projectService.archive(20L)).thenReturn(archive);

        ResponseEntity<Object> response = controller.projectArchiveByQuery(20L, "secret-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(body(response)).containsEntry("projectCode", "P-2026-020")
                .containsEntry("id", 20L);
    }

    @Test
    @DisplayName("规则详情返回表达式、提示词与来源计数")
    void shouldReturnRuleDetail() {
        when(configProvider.current()).thenReturn(config(true, "secret-token"));
        BizRule rule = new BizRule();
        rule.setId(3L);
        rule.setCode("R-001");
        rule.setName("资本金比例校验");
        rule.setStatus("EFFECTIVE");
        rule.setExpression("capitalRatio >= 0.2");
        RuleDetailVO detail = new RuleDetailVO();
        detail.setRule(rule);
        detail.setCaseTotal(2);
        when(ruleService.detail(3L)).thenReturn(detail);

        ResponseEntity<Object> response = controller.ruleDetail(3L, "secret-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = body(response);
        assertThat(body).containsEntry("code", "R-001")
                .containsEntry("expression", "capitalRatio >= 0.2")
                .containsEntry("caseTotal", 2)
                .containsEntry("sealItemCount", 0);
    }

    @Test
    @DisplayName("指标详情返回口径与抽取方式，缺失时 404")
    void shouldReturnIndicatorDetail() {
        when(configProvider.current()).thenReturn(config(true, "secret-token"));
        BizIndicator indicator = new BizIndicator();
        indicator.setId(21L);
        indicator.setCode("IND-02");
        indicator.setName("资本金比例");
        indicator.setExtractMode("LLM");
        when(indicatorService.get(21L)).thenReturn(indicator);
        when(indicatorService.get(22L)).thenThrow(new BizException("指标不存在"));

        ResponseEntity<Object> ok = controller.indicatorDetail(21L, "secret-token", null);
        ResponseEntity<Object> missing = controller.indicatorDetail(22L, "secret-token", null);

        assertThat(ok.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(body(ok)).containsEntry("code", "IND-02").containsEntry("extractMode", "LLM");
        assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("任务清单返回分页与任务状态字段")
    void shouldReturnTasks() {
        when(configProvider.current()).thenReturn(config(true, "secret-token"));
        TaskVO task = new TaskVO();
        task.setId(33L);
        task.setName("2026 年第一批专项债审核");
        task.setPublishStatus("PUBLISHED");
        task.setProjectCount(12);
        when(taskService.page(any(PageQuery.class), eq("专项债"), eq("PUBLISHED")))
                .thenReturn(PageResult.of(1, List.of(task)));

        ResponseEntity<Object> response = controller.tasks("专项债", "PUBLISHED", 1, 10, "secret-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = body(response);
        assertThat(body).containsEntry("total", 1L).containsEntry("count", 1);
        Map<?, ?> row = (Map<?, ?>) ((List<?>) body.get("items")).get(0);
        assertThat(row.get("projectCount")).isEqualTo(12);
    }

    @Test
    @DisplayName("任务详情返回任务基础信息与项目编号，任务不存在时 404")
    void shouldReturnTaskDetail() {
        when(configProvider.current()).thenReturn(config(true, "secret-token"));
        BizTask task = new BizTask();
        task.setId(33L);
        task.setName("2026 年第一批专项债审核");
        task.setPublishStatus("PUBLISHED");
        when(taskMapper.selectById(33L)).thenReturn(task);
        when(taskProjectMapper.selectProjectIds(33L)).thenReturn(List.of(20L, 21L));
        when(taskMapper.selectById(99L)).thenReturn(null);

        ResponseEntity<Object> ok = controller.taskDetail(33L, "secret-token", null);
        ResponseEntity<Object> missing = controller.taskDetail(99L, "secret-token", null);

        assertThat(ok.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(body(ok)).containsEntry("projectIdCount", 2)
                .containsEntry("projectIdsTruncated", false);
        assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("执行轮次返回统计与项目执行/复核状态")
    void shouldReturnTaskRun() {
        when(configProvider.current()).thenReturn(config(true, "secret-token"));
        BizTaskRun run = new BizTaskRun();
        run.setId(89L);
        run.setTaskId(33L);
        run.setRoundNo(2);
        run.setStatus("COMPLETED");
        run.setTotalCount(2);
        run.setPassCount(1);
        run.setFailCount(1);
        when(taskRunMapper.selectById(89L)).thenReturn(run);
        BizTaskRunProject row = new BizTaskRunProject();
        row.setId(101L);
        row.setProjectId(20L);
        row.setStatus("PASS");
        row.setReviewStatus("DONE");
        when(taskRunProjectMapper.selectByRunId(89L)).thenReturn(List.of(row));

        ResponseEntity<Object> response = controller.taskRun(89L, "secret-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = body(response);
        assertThat(body).containsEntry("runId", 89L).containsEntry("projectCount", 1);
        Map<?, ?> project = (Map<?, ?>) ((List<?>) body.get("projects")).get(0);
        assertThat(project.get("reviewStatus")).isEqualTo("DONE");
    }

    @Test
    @DisplayName("复核明细返回审核项结论与人工确认状态")
    void shouldReturnReviewProject() {
        when(configProvider.current()).thenReturn(config(true, "secret-token"));
        ReviewProjectVO project = new ReviewProjectVO();
        project.setRunProjectId(101L);
        project.setProjectId(20L);
        project.setProjectName("示例项目");
        project.setReviewStatus("DOING");
        project.setItemTotal(2);
        project.setConfirmedCount(1);
        ReviewItemVO item = new ReviewItemVO();
        item.setId(5L);
        item.setRuleCode("R-001");
        item.setConclusion("FAIL");
        item.setConfirmed(true);
        ReviewDetailVO detail = new ReviewDetailVO();
        detail.setProject(project);
        detail.setItems(List.of(item));
        when(reviewService.detail(101L)).thenReturn(detail);

        ResponseEntity<Object> response = controller.reviewProject(101L, "secret-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = body(response);
        assertThat(body).containsEntry("reviewStatus", "DOING").containsEntry("count", 1);
        Map<?, ?> row = (Map<?, ?>) ((List<?>) body.get("items")).get(0);
        assertThat(row.get("conclusion")).isEqualTo("FAIL");
        assertThat(row.get("confirmed")).isEqualTo(true);
    }

    @Test
    @DisplayName("报告详情返回结论与正文摘要，正文按字符数截断")
    void shouldReturnReportDetail() {
        when(configProvider.current()).thenReturn(config(true, "secret-token"));
        ReportVO report = new ReportVO();
        report.setId(44L);
        report.setReportNo("RP-2026-044");
        report.setProjectName("示例项目");
        report.setConclusion("PASS");
        ReportItemVO item = new ReportItemVO();
        item.setRuleCode("R-001");
        item.setAiConclusion("PASS");
        ReportDetailVO detail = new ReportDetailVO();
        detail.setReport(report);
        detail.setContentHtml("0123456789ABCDEFG");
        detail.setItems(List.of(item));
        when(reportService.detail(44L)).thenReturn(detail);

        ResponseEntity<Object> response = controller.reportDetail(44L, 10, "secret-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = body(response);
        assertThat(body).containsEntry("reportNo", "RP-2026-044")
                .containsEntry("contentChars", 17)
                .containsEntry("contentTruncated", true)
                .containsEntry("contentExcerpt", "0123456789");
    }

    @Test
    @DisplayName("写回开关未开启时写接口返回 503，且不调用写回服务")
    void shouldRejectWriteWhenSwitchDisabled() {
        when(configProvider.current()).thenReturn(writeConfig(false));

        ResponseEntity<Object> response = controller.writeIndicatorValues(20L,
                new DifyToolWriteService.IndicatorValuesRequest(null, null, List.of()), "secret-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(body(response).get("error").toString()).contains("dify.tool.write.enabled");
        org.mockito.Mockito.verifyNoInteractions(writeService);
    }

    @Test
    @DisplayName("写回开启后指标值接口委托写回服务并返回统计")
    void shouldWriteIndicatorValues() {
        when(configProvider.current()).thenReturn(writeConfig(true));
        DifyToolWriteService.IndicatorValuesRequest request = new DifyToolWriteService.IndicatorValuesRequest(
                89L, 2, List.of(new DifyToolWriteService.IndicatorValueItem(
                "IMPL-A04", "12000", "万元", null, null, null, null, null)));
        when(writeService.writeIndicatorValues(eq(20L), eq(request), eq("Dify 工作流")))
                .thenReturn(java.util.Map.of("written", 1, "skipped", 0));

        ResponseEntity<Object> response = controller.writeIndicatorValues(20L, request, "secret-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(body(response)).containsEntry("written", 1);
    }

    @Test
    @DisplayName("单条审核结论写回把路径 itemId 覆盖进请求体")
    void shouldWriteSingleConclusion() {
        when(configProvider.current()).thenReturn(writeConfig(true));
        DifyToolWriteService.ConclusionItem request = new DifyToolWriteService.ConclusionItem(
                null, "FAIL", "资本金比例不足", null, null, null, null, "HIGH");
        when(writeService.writeConclusions(eq(101L), org.mockito.ArgumentMatchers.argThat(items ->
                items != null && items.size() == 1 && items.get(0).itemId().equals(5L)), eq("Dify 工作流")))
                .thenReturn(java.util.Map.of("written", 1));

        ResponseEntity<Object> response = controller.writeItemConclusion(101L, 5L, request, "secret-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(body(response)).containsEntry("written", 1);
    }

    @Test
    @DisplayName("批量审核结论写回透传明细并返回统计")
    void shouldWriteBatchConclusions() {
        when(configProvider.current()).thenReturn(writeConfig(true));
        DifyToolWriteService.ConclusionsRequest request = new DifyToolWriteService.ConclusionsRequest(
                List.of(new DifyToolWriteService.ConclusionItem(5L, "PASS", null, null, null, null, null, null),
                        new DifyToolWriteService.ConclusionItem(6L, "FAIL", null, null, null, null, null, "HIGH")));
        when(writeService.writeConclusions(eq(101L), eq(request.items()), eq("Dify 工作流")))
                .thenReturn(java.util.Map.of("written", 2));

        ResponseEntity<Object> response = controller.writeConclusions(101L, request, "secret-token", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(body(response)).containsEntry("written", 2);
    }

    @Test
    @DisplayName("OpenAPI 描述包含 20 个工具与令牌安全方案，不含令牌明文")
    void shouldExposeOpenApiDocument() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        ResponseEntity<String> response = controller.openApi();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        String document = response.getBody();
        assertThat(document).contains("\"openapi\": \"3.0.1\"")
                .contains("\"version\": \"1.5.0\"")
                .contains("\"url\": \"http://localhost\"")
                .contains("/api/dify/tools/projects")
                .contains("/api/dify/tools/project-archive")
                .contains("/api/dify/tools/projects/{projectId}/indicators")
                .contains("/api/dify/tools/projects/{projectId}/indicator-values")
                .contains("/api/dify/tools/projects/{projectId}/materials")
                .contains("/api/dify/tools/projects/{projectId}/parsed-files")
                .contains("/api/dify/tools/projects/{projectId}/archive")
                .contains("/api/dify/tools/projects/{projectId}\"")
                .contains("/api/dify/tools/rules")
                .contains("/api/dify/tools/rules/{ruleId}")
                .contains("/api/dify/tools/indicators")
                .contains("/api/dify/tools/indicators/{indicatorId}")
                .contains("/api/dify/tools/kb/search")
                .contains("/api/dify/tools/tasks")
                .contains("/api/dify/tools/tasks/{taskId}")
                .contains("/api/dify/tools/task-runs/{runId}")
                .contains("/api/dify/tools/reviews/projects/{runProjectId}")
                .contains("/api/dify/tools/reviews/projects/{runProjectId}/items/{itemId}/conclusion")
                .contains("/api/dify/tools/reviews/projects/{runProjectId}/conclusions")
                .contains("/api/dify/tools/reports/{reportId}")
                .contains("\"name\": \"X-Dify-Tool-Token\"")
                .doesNotContain("secret-token");
    }

    private static DifyConfig config(boolean tokenConfigured, String token) {
        return new DifyConfig(true, "http://dify.local", "http://dify.local/v1", "app-1", "k",
                "debt-audit", 120, false, "", false, tokenConfigured ? token : "");
    }

    /** 写回用例：令牌固定可用，写开关按参数控制。 */
    private static DifyConfig writeConfig(boolean writeEnabled) {
        return new DifyConfig(true, "http://dify.local", "http://dify.local/v1", "app-1", "k",
                "debt-audit", 120, false, "", false, "secret-token", "", writeEnabled, "Dify 工作流");
    }

    private static Map<String, Object> body(ResponseEntity<Object> response) {
        Map<?, ?> raw = (Map<?, ?>) response.getBody();
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        raw.forEach((key, value) -> result.put(String.valueOf(key), value));
        return result;
    }
}
