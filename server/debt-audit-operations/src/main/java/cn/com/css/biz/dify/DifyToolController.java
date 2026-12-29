package cn.com.css.biz.dify;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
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
import cn.com.css.biz.entity.BizProjectDeclare;
import cn.com.css.biz.entity.BizProjectFile;
import cn.com.css.biz.entity.BizProjectIncome;
import cn.com.css.biz.entity.BizProjectRecord;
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
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dify 自定义工具接口：把平台既有能力（项目、指标、知识库检索）暴露给 Dify 工作流调用。
 *
 * <p>鉴权与平台登录态解耦：Dify 只支持静态密钥，故使用参数 {@code dify.tool.token} 配置的令牌，
 * 请求头可传 {@code X-Dify-Tool-Token}，也可用 {@code Authorization: Bearer <token>}。
 * 数据范围沿用当前租户上下文（无登录态时回落默认租户）。读接口只读业务数据；
 * 写回接口（指标值、审核结论）默认关闭，需把参数 {@code dify.tool.write.enabled} 置为 true，
 * 且只写 AI 产出字段，不触碰人工确认数据。
 *
 * <p>{@code /openapi.json} 输出可直接被 Dify「自定义工具」导入的 OpenAPI 3 描述，不含令牌明文。
 */
@RestController
@RequestMapping("/api/dify/tools")
@RequiredArgsConstructor
public class DifyToolController {

    private static final Logger log = LoggerFactory.getLogger(DifyToolController.class);

    public static final String TOKEN_HEADER = "X-Dify-Tool-Token";
    private static final String BEARER_PREFIX = "bearer ";
    private static final int MAX_ITEMS = 200;

    private final DifyConfigProvider configProvider;
    private final ProjectService projectService;
    private final ProjectMaterialService projectMaterialService;
    private final IndicatorService indicatorService;
    private final IndicatorValueService indicatorValueService;
    private final RuleService ruleService;
    private final TaskService taskService;
    private final ReviewService reviewService;
    private final ReportService reportService;
    private final DifyToolWriteService writeService;
    private final KbService kbService;
    private final BizKbLibMapper kbLibMapper;
    private final BizKbDocMapper kbDocMapper;
    private final BizParseTaskMapper parseTaskMapper;
    private final BizTaskMapper taskMapper;
    private final BizTaskProjectMapper taskProjectMapper;
    private final BizTaskRunMapper taskRunMapper;
    private final BizTaskRunProjectMapper taskRunProjectMapper;

    /** 工具清单：Dify 侧导入该地址即可生成 8 个自定义工具。 */
    @GetMapping(value = "/openapi.json", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> openApi() {
        String base = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(openApiDocument(base));
    }

    /** 项目查询：按关键字匹配项目编码/名称，供 Dify 定位项目后取详情或指标。 */
    @GetMapping("/projects")
    public ResponseEntity<Object> projects(@RequestParam(required = false) String keyword,
                                          @RequestParam(defaultValue = "1") long page,
                                          @RequestParam(defaultValue = "10") long size,
                                          @RequestHeader(value = TOKEN_HEADER, required = false) String tokenHeader,
                                          @RequestHeader(value = "Authorization", required = false) String authorization) {
        ResponseEntity<Object> denied = authorize(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }
        PageQuery query = new PageQuery();
        query.setPageNum(Math.max(1, page));
        query.setPageSize(Math.min(Math.max(1, size), 50));
        PageResult<ProjectVO> result = projectService.page(query, keyword, null, null,
                null, null, null, null);
        List<Map<String, Object>> items = new ArrayList<>();
        for (ProjectVO project : result.getRecords()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", project.getId());
            item.put("projectCode", project.getProjectCode());
            item.put("projectName", project.getProjectName());
            item.put("region", project.getRegion());
            item.put("batch", project.getBatch());
            item.put("unit", project.getUnit());
            item.put("projectType", project.getProjectType());
            item.put("fundField", project.getFundField());
            item.put("applyAmount", project.getApplyAmount());
            item.put("materialCompleteness", project.getMaterialCompleteness());
            item.put("bondTerm", project.getBondTerm());
            items.add(item);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("total", result.getTotal());
        body.put("items", items);
        return ResponseEntity.ok(body);
    }

    /** 项目指标值：返回最近提取的指标值与缺失原因，供 Dify 判定材料齐备性。 */
    @GetMapping("/projects/{projectId}/indicators")
    public ResponseEntity<Object> indicators(@PathVariable Long projectId,
                                            @RequestHeader(value = TOKEN_HEADER, required = false) String tokenHeader,
                                            @RequestHeader(value = "Authorization", required = false) String authorization) {
        ResponseEntity<Object> denied = authorize(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }
        List<BizIndicatorValue> values = indicatorValueService.list(projectId, null);
        List<Map<String, Object>> items = new ArrayList<>();
        for (BizIndicatorValue value : values) {
            if (items.size() >= MAX_ITEMS) {
                break;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("indicatorCode", value.getIndicatorCode());
            item.put("indicatorName", value.getIndicatorName());
            item.put("roundNo", value.getRoundNo());
            item.put("valueText", value.getValueText());
            item.put("unit", value.getUnit());
            item.put("confidence", value.getConfidence());
            item.put("missingReason", value.getMissingReason());
            item.put("sourceDoc", value.getSourceDoc());
            item.put("sourcePage", value.getSourcePage());
            items.add(item);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("projectId", projectId);
        body.put("count", items.size());
        body.put("items", items);
        return ResponseEntity.ok(body);
    }

    /** 知识库检索：复用平台混合检索（向量 0.7 + 关键词 0.3），返回带出处片段。 */
    @GetMapping("/kb/search")
    public ResponseEntity<Object> kbSearch(@RequestParam String query,
                                          @RequestParam(required = false) Long libId,
                                          @RequestParam(defaultValue = "5") Integer topK,
                                          @RequestHeader(value = TOKEN_HEADER, required = false) String tokenHeader,
                                          @RequestHeader(value = "Authorization", required = false) String authorization) {
        ResponseEntity<Object> denied = authorize(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }
        if (query == null || query.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "查询内容 query 不能为空"));
        }
        int size = Math.min(Math.max(topK == null ? 5 : topK, 1), 20);
        List<KbSearchResultVO> hits;
        try {
            hits = kbService.search(query, libId, size);
        } catch (BizException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
        List<Map<String, Object>> fragments = new ArrayList<>();
        for (KbSearchResultVO hit : hits) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("docName", hit.getDocName());
            item.put("libName", hit.getLibName());
            item.put("pageNo", hit.getPageNo());
            item.put("section", hit.getSection());
            item.put("content", hit.getContent());
            item.put("score", hit.getScore());
            item.put("method", hit.getMethod());
            fragments.add(item);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("query", query);
        body.put("topK", size);
        body.put("hitCount", fragments.size());
        body.put("fragments", fragments);
        return ResponseEntity.ok(body);
    }

    /** 项目详情：项目一户式里的基本信息与各项数量，供 Dify 判断项目画像。 */
    @GetMapping("/projects/{projectId}")
    public ResponseEntity<Object> projectDetail(@PathVariable Long projectId,
                                               @RequestHeader(value = TOKEN_HEADER, required = false) String tokenHeader,
                                               @RequestHeader(value = "Authorization", required = false) String authorization) {
        ResponseEntity<Object> denied = authorize(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }
        ProjectArchiveVO archive;
        try {
            archive = projectService.archive(projectId);
        } catch (BizException e) {
            return ResponseEntity.status(404).body(Map.of("error", e.getMessage()));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", archive.getId());
        body.put("projectCode", archive.getProjectCode());
        body.put("projectName", archive.getProjectName());
        body.put("region", archive.getRegion());
        body.put("unit", archive.getUnit());
        body.put("dept", archive.getDept());
        body.put("projectType", archive.getProjectType());
        body.put("fundField", archive.getFundField());
        body.put("investAmount", archive.getInvestAmount());
        body.put("applyAmount", archive.getApplyAmount());
        body.put("bondTerm", archive.getBondTerm());
        body.put("buildStatus", archive.getBuildStatus());
        body.put("startDate", archive.getStartDate());
        body.put("annualCost", archive.getAnnualCost());
        body.put("coverage", archive.getCoverage());
        body.put("fileCount", archive.getFiles() == null ? 0 : archive.getFiles().size());
        body.put("declareCount", archive.getDeclares() == null ? 0 : archive.getDeclares().size());
        body.put("incomeCount", archive.getIncomes() == null ? 0 : archive.getIncomes().size());
        return ResponseEntity.ok(body);
    }

    /** 项目材料：申报材料清单、必传/已上传情况，供 Dify 判定材料齐备性。 */
    @GetMapping("/projects/{projectId}/materials")
    public ResponseEntity<Object> materials(@PathVariable Long projectId,
                                           @RequestHeader(value = TOKEN_HEADER, required = false) String tokenHeader,
                                           @RequestHeader(value = "Authorization", required = false) String authorization) {
        ResponseEntity<Object> denied = authorize(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }
        ProjectMaterialVO material;
        try {
            material = projectMaterialService.materials(projectId);
        } catch (BizException e) {
            return ResponseEntity.status(404).body(Map.of("error", e.getMessage()));
        }
        List<Map<String, Object>> items = new ArrayList<>();
        List<BizProjectFile> files = material.getFiles() == null ? List.of() : material.getFiles();
        for (BizProjectFile file : files) {
            if (items.size() >= MAX_ITEMS) {
                break;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("fileId", file.getId());
            item.put("fileName", file.getFileName());
            item.put("fileSize", file.getFileSize());
            item.put("requiredFlag", file.getRequiredFlag());
            item.put("uploadedFlag", file.getUploadedFlag());
            items.add(item);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("projectId", material.getProjectId());
        body.put("projectName", material.getProjectName());
        body.put("requiredCount", material.getRequiredCount());
        body.put("uploadedRequiredCount", material.getUploadedRequiredCount());
        body.put("completed", material.isCompleted());
        body.put("count", items.size());
        body.put("items", items);
        return ResponseEntity.ok(body);
    }

    /**
     * 文件解析结果：汇总项目资料库中的真实解析文本与解析任务状态。
     * 材料登记本身不保存文件二进制，项目资料库文本由解析服务或文档导入回填。
     */
    @GetMapping("/projects/{projectId}/parsed-files")
    public ResponseEntity<Object> parsedFiles(@PathVariable Long projectId,
                                              @RequestParam(defaultValue = "800") Integer excerptChars,
                                              @RequestParam(required = false) String keywords,
                                              @RequestHeader(value = TOKEN_HEADER, required = false) String tokenHeader,
                                              @RequestHeader(value = "Authorization", required = false) String authorization) {
        ResponseEntity<Object> denied = authorize(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }

        ProjectArchiveVO project;
        try {
            project = projectService.archive(projectId);
        } catch (BizException e) {
            return ResponseEntity.status(404).body(Map.of("error", e.getMessage()));
        }

        int excerptLimit = Math.min(Math.max(excerptChars == null ? 800 : excerptChars, 0), 4000);
        List<String> keywordList = parseKeywords(keywords);
        List<BizKbLib> libs = kbLibMapper.selectList(new LambdaQueryWrapper<BizKbLib>()
                .eq(BizKbLib::getProjectId, projectId)
                .orderByAsc(BizKbLib::getId));
        List<Long> libIds = libs.stream().map(BizKbLib::getId).toList();

        List<Map<String, Object>> documents = new ArrayList<>();
        if (!libIds.isEmpty()) {
            Page<BizKbDoc> page = kbDocMapper.selectPage(new Page<>(1, MAX_ITEMS),
                    new LambdaQueryWrapper<BizKbDoc>()
                            .in(BizKbDoc::getLibId, libIds)
                            .orderByAsc(BizKbDoc::getLibId)
                            .orderByAsc(BizKbDoc::getId));
            for (BizKbDoc doc : page.getRecords()) {
                String fullText = doc.getContentText() == null ? "" : doc.getContentText().strip();
                String excerpt = fullText.length() <= excerptLimit
                        ? fullText : fullText.substring(0, excerptLimit);
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("source", "KNOWLEDGE_BASE");
                item.put("docId", doc.getId());
                item.put("libId", doc.getLibId());
                item.put("fileName", doc.getDocName());
                item.put("fileType", doc.getFileType());
                item.put("pageCount", doc.getPageCount());
                item.put("chunkCount", doc.getChunkCount());
                item.put("indexMethod", doc.getIndexMethod());
                item.put("sliceSource", doc.getSliceSource());
                item.put("status", doc.getStatus());
                item.put("textLength", fullText.length());
                item.put("excerptTruncated", fullText.length() > excerptLimit);
                item.put("excerpt", excerpt);
                item.put("metrics", contentMetrics(fullText));
                if (!keywordList.isEmpty()) {
                    item.put("keywordMatches", matchKeywords(fullText, keywordList));
                }
                documents.add(item);
            }
        }

        Page<BizParseTask> taskPage = parseTaskMapper.selectPage(new Page<>(1, 50),
                new LambdaQueryWrapper<BizParseTask>()
                        .eq(BizParseTask::getProjectId, projectId)
                        .orderByDesc(BizParseTask::getCreateTime)
                        .orderByDesc(BizParseTask::getId));
        List<Map<String, Object>> parseTasks = new ArrayList<>();
        for (BizParseTask task : taskPage.getRecords()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("source", "PARSE_TASK");
            item.put("taskId", task.getId());
            item.put("fileName", task.getFileName());
            item.put("fileType", task.getFileType());
            item.put("status", task.getStatus());
            item.put("parseMethod", task.getParseMethod());
            item.put("parseRoute", task.getParseRoute());
            item.put("docType", task.getDocType());
            item.put("pageCount", task.getPageCount());
            item.put("tableCount", task.getTableCount());
            item.put("stampCount", task.getStampCount());
            item.put("textLength", task.getTextLength());
            item.put("confidence", task.getConfidence());
            item.put("failReason", task.getFailReason());
            item.put("finishTime", task.getFinishTime());
            parseTasks.add(item);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("projectId", projectId);
        body.put("projectName", project.getProjectName());
        body.put("libraryCount", libs.size());
        body.put("documentCount", documents.size());
        body.put("parseTaskCount", parseTasks.size());
        body.put("items", documents);
        body.put("parseTasks", parseTasks);
        if (documents.isEmpty() && parseTasks.isEmpty()) {
            body.put("message", "未查询到项目资料库解析文本或解析任务；请先完成材料解析或知识库导入。");
        }
        return ResponseEntity.ok(body);
    }

    /** 规则清单：按关键字/状态返回规则目录（分组平铺），供 Dify 选取审核规则。 */
    @GetMapping("/rules")
    public ResponseEntity<Object> rules(@RequestParam(required = false) String keyword,
                                       @RequestParam(required = false) String status,
                                       @RequestHeader(value = TOKEN_HEADER, required = false) String tokenHeader,
                                       @RequestHeader(value = "Authorization", required = false) String authorization) {
        ResponseEntity<Object> denied = authorize(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }
        RuleTreeVO tree = ruleService.tree(keyword, status);
        List<Map<String, Object>> items = new ArrayList<>();
        for (RuleTreeVO.RuleGroupVO group : tree.getGroups()) {
            for (RuleTreeVO.RuleLiteVO rule : group.getRules()) {
                if (items.size() >= MAX_ITEMS) {
                    break;
                }
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rule.getId());
                item.put("code", rule.getCode());
                item.put("name", rule.getName());
                item.put("l1", rule.getL1());
                item.put("l2", rule.getL2());
                item.put("analysisType", rule.getAnalysisType());
                item.put("ruleType", rule.getRuleType());
                item.put("status", rule.getStatus());
                item.put("isKey", rule.getIsKey());
                item.put("versionNo", rule.getVersionNo());
                items.add(item);
            }
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("total", tree.getTotal());
        body.put("effective", tree.getEffective());
        body.put("count", items.size());
        body.put("items", items);
        return ResponseEntity.ok(body);
    }

    /** 指标定义：指标口径与抽取方式，供 Dify 判断项目材料里应抽取哪些字段。 */
    @GetMapping("/indicators")
    public ResponseEntity<Object> indicators(@RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) String category,
                                            @RequestHeader(value = TOKEN_HEADER, required = false) String tokenHeader,
                                            @RequestHeader(value = "Authorization", required = false) String authorization) {
        ResponseEntity<Object> denied = authorize(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }
        IndicatorTreeVO tree = indicatorService.tree(category, keyword);
        List<Map<String, Object>> items = new ArrayList<>();
        for (var group : tree.getGroups()) {
            for (BizIndicator indicator : group.getItems()) {
                if (items.size() >= MAX_ITEMS) {
                    break;
                }
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", indicator.getId());
                item.put("parentId", indicator.getParentId());
                item.put("level", indicator.getLevel());
                item.put("category", indicator.getCategory());
                item.put("code", indicator.getCode());
                item.put("name", indicator.getName());
                item.put("extractMode", indicator.getExtractMode());
                item.put("fragmentMode", indicator.getFragmentMode());
                item.put("fieldName", indicator.getFieldName());
                item.put("docName", indicator.getDocName());
                item.put("status", indicator.getStatus());
                item.put("remark", indicator.getRemark());
                items.add(item);
            }
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("total", tree.getTotal());
        body.put("enabled", tree.getEnabled());
        body.put("count", items.size());
        body.put("items", items);
        return ResponseEntity.ok(body);
    }

    /** 项目档案明细：审批、收入、申报、档案记录与附件清单，供 Dify 做完整性核对。 */
    @GetMapping("/projects/{projectId}/archive")
    public ResponseEntity<Object> projectArchive(@PathVariable Long projectId,
                                                 @RequestHeader(value = TOKEN_HEADER, required = false) String tokenHeader,
                                                 @RequestHeader(value = "Authorization", required = false) String authorization) {
        ResponseEntity<Object> denied = authorize(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }
        return archiveBody(projectId);
    }

    /** 项目档案明细（查询参数版）：Dify 首个节点可直接在 PARAMS 里动态传 projectId。 */
    @GetMapping("/project-archive")
    public ResponseEntity<Object> projectArchiveByQuery(@RequestParam Long projectId,
                                                        @RequestHeader(value = TOKEN_HEADER, required = false) String tokenHeader,
                                                        @RequestHeader(value = "Authorization", required = false) String authorization) {
        ResponseEntity<Object> denied = authorize(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }
        return archiveBody(projectId);
    }

    private ResponseEntity<Object> archiveBody(Long projectId) {
        ProjectArchiveVO archive;
        try {
            archive = projectService.archive(projectId);
        } catch (BizException e) {
            return ResponseEntity.status(404).body(Map.of("error", e.getMessage()));
        }
        List<BizProjectApproval> approvals = archive.getApprovals() == null ? List.of() : archive.getApprovals();
        List<BizProjectIncome> incomes = archive.getIncomes() == null ? List.of() : archive.getIncomes();
        List<BizProjectDeclare> declares = archive.getDeclares() == null ? List.of() : archive.getDeclares();
        List<BizProjectRecord> records = archive.getRecords() == null ? List.of() : archive.getRecords();
        List<BizProjectFile> files = archive.getFiles() == null ? List.of() : archive.getFiles();

        List<Map<String, Object>> approvalItems = new ArrayList<>();
        for (BizProjectApproval item : approvals) {
            if (approvalItems.size() >= MAX_ITEMS) {
                break;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("itemName", item.getItemName());
            row.put("docNo", item.getDocNo());
            row.put("itemDate", item.getItemDate());
            row.put("status", item.getStatus());
            approvalItems.add(row);
        }
        List<Map<String, Object>> incomeItems = new ArrayList<>();
        for (BizProjectIncome item : incomes) {
            if (incomeItems.size() >= MAX_ITEMS) {
                break;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("year", item.getYear());
            row.put("sourceName", item.getSourceName());
            row.put("amountText", item.getAmountText());
            incomeItems.add(row);
        }
        List<Map<String, Object>> declareItems = new ArrayList<>();
        for (BizProjectDeclare item : declares) {
            if (declareItems.size() >= MAX_ITEMS) {
                break;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("label", item.getItemLabel());
            row.put("value", item.getItemValue());
            declareItems.add(row);
        }
        List<Map<String, Object>> recordItems = new ArrayList<>();
        for (BizProjectRecord item : records) {
            if (recordItems.size() >= MAX_ITEMS) {
                break;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("occurredAt", item.getOccurredAt());
            row.put("content", truncate(item.getContent(), 500));
            row.put("tagText", item.getTagText());
            row.put("tagColor", item.getTagColor());
            recordItems.add(row);
        }
        List<Map<String, Object>> fileItems = new ArrayList<>();
        for (BizProjectFile item : files) {
            if (fileItems.size() >= MAX_ITEMS) {
                break;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("fileId", item.getId());
            row.put("fileName", item.getFileName());
            row.put("fileSize", item.getFileSize());
            row.put("requiredFlag", item.getRequiredFlag());
            row.put("uploadedFlag", item.getUploadedFlag());
            fileItems.add(row);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", archive.getId());
        body.put("projectCode", archive.getProjectCode());
        body.put("projectName", archive.getProjectName());
        body.put("region", archive.getRegion());
        body.put("unit", archive.getUnit());
        body.put("dept", archive.getDept());
        body.put("projectType", archive.getProjectType());
        body.put("fundField", archive.getFundField());
        body.put("investAmount", archive.getInvestAmount());
        body.put("applyAmount", archive.getApplyAmount());
        body.put("bondTerm", archive.getBondTerm());
        body.put("buildStatus", archive.getBuildStatus());
        body.put("startDate", archive.getStartDate());
        body.put("annualCost", archive.getAnnualCost());
        body.put("coverage", archive.getCoverage());
        body.put("approvalCount", approvals.size());
        body.put("incomeCount", incomes.size());
        body.put("declareCount", declares.size());
        body.put("recordCount", records.size());
        body.put("fileCount", files.size());
        body.put("truncated", approvals.size() > MAX_ITEMS || incomes.size() > MAX_ITEMS
                || declares.size() > MAX_ITEMS || records.size() > MAX_ITEMS || files.size() > MAX_ITEMS);
        body.put("approvals", approvalItems);
        body.put("incomes", incomeItems);
        body.put("declares", declareItems);
        body.put("records", recordItems);
        body.put("files", fileItems);
        return ResponseEntity.ok(body);
    }

    /** 规则详情：表达式、提示词与来源分类，供 Dify 判定规则口径与执行方式。 */
    @GetMapping("/rules/{ruleId}")
    public ResponseEntity<Object> ruleDetail(@PathVariable Long ruleId,
                                             @RequestHeader(value = TOKEN_HEADER, required = false) String tokenHeader,
                                             @RequestHeader(value = "Authorization", required = false) String authorization) {
        ResponseEntity<Object> denied = authorize(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }
        RuleDetailVO detail;
        try {
            detail = ruleService.detail(ruleId);
        } catch (BizException e) {
            return ResponseEntity.status(404).body(Map.of("error", e.getMessage()));
        }
        BizRule rule = detail == null ? null : detail.getRule();
        if (rule == null) {
            return ResponseEntity.status(404).body(Map.of("error", "规则不存在"));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", rule.getId());
        body.put("code", rule.getCode());
        body.put("name", rule.getName());
        body.put("l1", rule.getL1());
        body.put("l2", rule.getL2());
        body.put("analysisType", rule.getAnalysisType());
        body.put("ruleType", rule.getRuleType());
        body.put("status", rule.getStatus());
        body.put("isKey", rule.getIsKey());
        body.put("versionNo", rule.getVersionNo());
        body.put("content", truncate(rule.getContent(), 2000));
        body.put("description", truncate(rule.getDescription(), 1000));
        body.put("expression", truncate(rule.getExpression(), 2000));
        body.put("aiSystemPrompt", truncate(rule.getAiSystemPrompt(), 2000));
        body.put("aiUserPrompt", truncate(rule.getAiUserPrompt(), 2000));
        body.put("aiMinConfidence", rule.getAiMinConfidence());
        body.put("projectType", rule.getProjectType());
        body.put("fundField", rule.getFundField());
        body.put("remark", truncate(rule.getRemark(), 500));
        body.put("caseTotal", detail.getCaseTotal());
        body.put("sealItemCount", detail.getSealItems() == null ? 0 : detail.getSealItems().size());
        body.put("ocrItemCount", detail.getOcrItems() == null ? 0 : detail.getOcrItems().size());
        body.put("updateTime", rule.getUpdateTime());
        return ResponseEntity.ok(body);
    }

    /** 指标详情：口径口径、抽取与切分方式、来源文档，供 Dify 判断该指标从哪里取值。 */
    @GetMapping("/indicators/{indicatorId}")
    public ResponseEntity<Object> indicatorDetail(@PathVariable Long indicatorId,
                                                  @RequestHeader(value = TOKEN_HEADER, required = false) String tokenHeader,
                                                  @RequestHeader(value = "Authorization", required = false) String authorization) {
        ResponseEntity<Object> denied = authorize(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }
        BizIndicator indicator;
        try {
            indicator = indicatorService.get(indicatorId);
        } catch (BizException e) {
            return ResponseEntity.status(404).body(Map.of("error", e.getMessage()));
        }
        if (indicator == null) {
            return ResponseEntity.status(404).body(Map.of("error", "指标不存在"));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", indicator.getId());
        body.put("parentId", indicator.getParentId());
        body.put("level", indicator.getLevel());
        body.put("category", indicator.getCategory());
        body.put("code", indicator.getCode());
        body.put("shortCode", indicator.getShortCode());
        body.put("name", indicator.getName());
        body.put("extractMode", indicator.getExtractMode());
        body.put("fragmentMode", indicator.getFragmentMode());
        body.put("fieldName", indicator.getFieldName());
        body.put("docName", indicator.getDocName());
        body.put("status", indicator.getStatus());
        body.put("promptSegment", truncate(indicator.getPromptSegment(), 1500));
        body.put("promptExtract", truncate(indicator.getPromptExtract(), 2000));
        body.put("sqlText", truncate(indicator.getSqlText(), 1500));
        body.put("remark", truncate(indicator.getRemark(), 500));
        body.put("updateTime", indicator.getUpdateTime());
        return ResponseEntity.ok(body);
    }

    /** 任务清单：按关键字与发布状态分页返回审核任务，供 Dify 定位任务与批次。 */
    @GetMapping("/tasks")
    public ResponseEntity<Object> tasks(@RequestParam(required = false) String keyword,
                                        @RequestParam(required = false) String publishStatus,
                                        @RequestParam(defaultValue = "1") long page,
                                        @RequestParam(defaultValue = "10") long size,
                                        @RequestHeader(value = TOKEN_HEADER, required = false) String tokenHeader,
                                        @RequestHeader(value = "Authorization", required = false) String authorization) {
        ResponseEntity<Object> denied = authorize(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }
        PageQuery query = new PageQuery();
        query.setPageNum(Math.max(1, page));
        query.setPageSize(Math.min(Math.max(1, size), 50));
        PageResult<TaskVO> result = taskService.page(query, keyword, publishStatus);
        List<Map<String, Object>> items = new ArrayList<>();
        for (TaskVO task : result.getRecords()) {
            if (items.size() >= MAX_ITEMS) {
                break;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", task.getId());
            item.put("name", task.getName());
            item.put("batch", task.getBatch());
            item.put("execMode", task.getExecMode());
            item.put("publishStatus", task.getPublishStatus());
            item.put("execStatus", task.getExecStatus());
            item.put("projectCount", task.getProjectCount());
            item.put("execRound", task.getExecRound());
            item.put("workflowId", task.getWorkflowId());
            item.put("region", task.getRegion());
            item.put("auditTier", task.getAuditTier());
            item.put("createTime", task.getCreateTime());
            items.add(item);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("total", result.getTotal());
        body.put("count", items.size());
        body.put("items", items);
        return ResponseEntity.ok(body);
    }

    /** 任务详情：任务基础信息与分配项目编号，供 Dify 取任务范围后逐项目执行。 */
    @GetMapping("/tasks/{taskId}")
    public ResponseEntity<Object> taskDetail(@PathVariable Long taskId,
                                             @RequestHeader(value = TOKEN_HEADER, required = false) String tokenHeader,
                                             @RequestHeader(value = "Authorization", required = false) String authorization) {
        ResponseEntity<Object> denied = authorize(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }
        BizTask task = taskMapper.selectById(taskId);
        if (task == null) {
            return ResponseEntity.status(404).body(Map.of("error", "任务不存在"));
        }
        List<Long> projectIds = taskProjectMapper.selectProjectIds(taskId);
        List<Long> visibleIds = projectIds == null ? List.of()
                : projectIds.subList(0, Math.min(projectIds.size(), MAX_ITEMS));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", task.getId());
        body.put("name", task.getName());
        body.put("batch", task.getBatch());
        body.put("execMode", task.getExecMode());
        body.put("publishStatus", task.getPublishStatus());
        body.put("execStatus", task.getExecStatus());
        body.put("projectCount", task.getProjectCount());
        body.put("execRound", task.getExecRound());
        body.put("workflowId", task.getWorkflowId());
        body.put("remark", truncate(task.getRemark(), 500));
        body.put("createTime", task.getCreateTime());
        body.put("projectIdCount", projectIds == null ? 0 : projectIds.size());
        body.put("projectIds", visibleIds);
        body.put("projectIdsTruncated", projectIds != null && projectIds.size() > MAX_ITEMS);
        return ResponseEntity.ok(body);
    }

    /** 执行轮次：轮次统计与该轮项目执行/复核状态，供 Dify 判断哪些项目还需处理。 */
    @GetMapping("/task-runs/{runId}")
    public ResponseEntity<Object> taskRun(@PathVariable Long runId,
                                          @RequestHeader(value = TOKEN_HEADER, required = false) String tokenHeader,
                                          @RequestHeader(value = "Authorization", required = false) String authorization) {
        ResponseEntity<Object> denied = authorize(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }
        BizTaskRun run = taskRunMapper.selectById(runId);
        if (run == null) {
            return ResponseEntity.status(404).body(Map.of("error", "执行轮次不存在"));
        }
        List<BizTaskRunProject> rows = taskRunProjectMapper.selectByRunId(runId);
        List<Map<String, Object>> projects = new ArrayList<>();
        for (BizTaskRunProject row : rows) {
            if (projects.size() >= MAX_ITEMS) {
                break;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("runProjectId", row.getId());
            item.put("projectId", row.getProjectId());
            item.put("status", row.getStatus());
            item.put("progress", row.getProgress());
            item.put("riskLevel", row.getRiskLevel());
            item.put("reviewStatus", row.getReviewStatus());
            item.put("itemTotal", row.getItemTotal());
            item.put("confirmedCount", row.getConfirmedCount());
            item.put("reviewResult", row.getReviewResult());
            item.put("errorMessage", truncate(row.getErrorMessage(), 300));
            projects.add(item);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("runId", run.getId());
        body.put("taskId", run.getTaskId());
        body.put("roundNo", run.getRoundNo());
        body.put("status", run.getStatus());
        body.put("engine", run.getEngine());
        body.put("execScope", run.getExecScope());
        body.put("workflowRunId", run.getWorkflowRunId());
        body.put("errorMessage", truncate(run.getErrorMessage(), 300));
        body.put("totalCount", run.getTotalCount());
        body.put("passCount", run.getPassCount());
        body.put("failCount", run.getFailCount());
        body.put("insufficientCount", run.getInsufficientCount());
        body.put("startTime", run.getStartTime());
        body.put("endTime", run.getEndTime());
        body.put("projectCount", rows == null ? 0 : rows.size());
        body.put("projects", projects);
        return ResponseEntity.ok(body);
    }

    /** 复核明细：审核项结论、依据与人工确认状态，供 Dify 判断复核进度与未确认项。 */
    @GetMapping("/reviews/projects/{runProjectId}")
    public ResponseEntity<Object> reviewProject(@PathVariable Long runProjectId,
                                                @RequestHeader(value = TOKEN_HEADER, required = false) String tokenHeader,
                                                @RequestHeader(value = "Authorization", required = false) String authorization) {
        ResponseEntity<Object> denied = authorize(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }
        ReviewDetailVO detail;
        try {
            detail = reviewService.detail(runProjectId);
        } catch (BizException e) {
            return ResponseEntity.status(404).body(Map.of("error", e.getMessage()));
        }
        ReviewProjectVO project = detail.getProject();
        List<ReviewItemVO> reviewItems = detail.getItems() == null ? List.of() : detail.getItems();
        List<Map<String, Object>> items = new ArrayList<>();
        for (ReviewItemVO item : reviewItems) {
            if (items.size() >= MAX_ITEMS) {
                break;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("itemId", item.getId());
            row.put("dim", item.getDim());
            row.put("ruleCode", item.getRuleCode());
            row.put("ruleDesc", truncate(item.getRuleDesc(), 500));
            row.put("riskLevel", item.getRiskLevel());
            row.put("conclusion", item.getConclusion());
            row.put("basis", truncate(item.getBasis(), 1000));
            row.put("hint", truncate(item.getHint(), 500));
            row.put("locationFile", item.getLocationFile());
            row.put("locationField", item.getLocationField());
            row.put("confirmResult", item.getConfirmResult());
            row.put("confirmOpinion", truncate(item.getConfirmOpinion(), 500));
            row.put("confirmed", item.getConfirmed());
            row.put("confirmBy", item.getConfirmBy());
            items.add(row);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("runProjectId", project.getRunProjectId());
        body.put("runId", project.getRunId());
        body.put("roundNo", project.getRoundNo());
        body.put("taskId", project.getTaskId());
        body.put("taskName", project.getTaskName());
        body.put("projectId", project.getProjectId());
        body.put("projectCode", project.getProjectCode());
        body.put("projectName", project.getProjectName());
        body.put("status", project.getStatus());
        body.put("riskLevel", project.getRiskLevel());
        body.put("reviewStatus", project.getReviewStatus());
        body.put("itemTotal", project.getItemTotal());
        body.put("confirmedCount", project.getConfirmedCount());
        body.put("reviewResult", project.getReviewResult());
        body.put("reviewOpinion", truncate(project.getReviewOpinion(), 1000));
        body.put("reviewerName", project.getReviewerName());
        body.put("reviewTime", project.getReviewTime());
        body.put("count", items.size());
        body.put("items", items);
        return ResponseEntity.ok(body);
    }

    /** 报告详情：报告结论、审核项与正文摘要，正文按字符数截断，不返回 PDF 二进制。 */
    @GetMapping("/reports/{reportId}")
    public ResponseEntity<Object> reportDetail(@PathVariable Long reportId,
                                               @RequestParam(defaultValue = "4000") Integer contentChars,
                                               @RequestHeader(value = TOKEN_HEADER, required = false) String tokenHeader,
                                               @RequestHeader(value = "Authorization", required = false) String authorization) {
        ResponseEntity<Object> denied = authorize(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }
        ReportDetailVO detail;
        try {
            detail = reportService.detail(reportId);
        } catch (BizException e) {
            return ResponseEntity.status(404).body(Map.of("error", e.getMessage()));
        }
        ReportVO report = detail.getReport();
        if (report == null) {
            return ResponseEntity.status(404).body(Map.of("error", "报告不存在"));
        }
        int limit = Math.min(Math.max(contentChars == null ? 4000 : contentChars, 0), 20000);
        String content = detail.getContentHtml() == null ? "" : detail.getContentHtml();
        List<ReportItemVO> reportItems = detail.getItems() == null ? List.of() : detail.getItems();
        List<Map<String, Object>> items = new ArrayList<>();
        for (ReportItemVO item : reportItems) {
            if (items.size() >= MAX_ITEMS) {
                break;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("dim", item.getDim());
            row.put("ruleCode", item.getRuleCode());
            row.put("ruleDesc", truncate(item.getRuleDesc(), 500));
            row.put("aiConclusion", item.getAiConclusion());
            row.put("aiBasis", truncate(item.getAiBasis(), 1000));
            row.put("confirmConclusion", item.getConfirmConclusion());
            row.put("confirmed", item.getConfirmed());
            row.put("riskLevel", item.getRiskLevel());
            row.put("locationFile", item.getLocationFile());
            items.add(row);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", report.getId());
        body.put("reportNo", report.getReportNo());
        body.put("projectId", report.getProjectId());
        body.put("projectCode", report.getProjectCode());
        body.put("projectName", report.getProjectName());
        body.put("batchName", report.getBatchName());
        body.put("taskId", report.getTaskId());
        body.put("taskName", report.getTaskName());
        body.put("runProjectId", report.getRunProjectId());
        body.put("conclusion", report.getConclusion());
        body.put("riskLevel", report.getRiskLevel());
        body.put("status", report.getStatus());
        body.put("templateName", report.getTemplateName());
        body.put("generatedTime", report.getGeneratedTime());
        body.put("finalizedTime", report.getFinalizedTime());
        body.put("archivedTime", report.getArchivedTime());
        body.put("itemCount", reportItems.size());
        body.put("items", items);
        body.put("contentChars", content.length());
        body.put("contentTruncated", content.length() > limit);
        body.put("contentExcerpt", truncate(content, limit));
        return ResponseEntity.ok(body);
    }

    /** 指标值写回：工作流把提取结果回写项目指标值，人工修正值优先不被覆盖。 */
    @PostMapping("/projects/{projectId}/indicator-values")
    public ResponseEntity<Object> writeIndicatorValues(@PathVariable Long projectId,
                                                       @RequestBody(required = false) DifyToolWriteService.IndicatorValuesRequest request,
                                                       @RequestHeader(value = TOKEN_HEADER, required = false) String tokenHeader,
                                                       @RequestHeader(value = "Authorization", required = false) String authorization) {
        ResponseEntity<Object> denied = authorizeWrite(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }
        try {
            return ResponseEntity.ok(writeService.writeIndicatorValues(projectId, request,
                    configProvider.current().writeOperator()));
        } catch (BizException e) {
            return writeError(e);
        }
    }

    /** 单条审核项 AI 结论写回：只写结论类字段，人工确认字段不受影响。 */
    @PostMapping("/reviews/projects/{runProjectId}/items/{itemId}/conclusion")
    public ResponseEntity<Object> writeItemConclusion(@PathVariable Long runProjectId,
                                                      @PathVariable Long itemId,
                                                      @RequestBody(required = false) DifyToolWriteService.ConclusionItem request,
                                                      @RequestHeader(value = TOKEN_HEADER, required = false) String tokenHeader,
                                                      @RequestHeader(value = "Authorization", required = false) String authorization) {
        ResponseEntity<Object> denied = authorizeWrite(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }
        DifyToolWriteService.ConclusionItem item = request == null ? null
                : new DifyToolWriteService.ConclusionItem(itemId, request.conclusion(), request.basis(),
                        request.hint(), request.summary(), request.locationFile(), request.locationField(),
                        request.riskLevel());
        try {
            return ResponseEntity.ok(writeService.writeConclusions(runProjectId,
                    item == null ? List.of() : List.of(item),
                    configProvider.current().writeOperator()));
        } catch (BizException e) {
            return writeError(e);
        }
    }

    /** 批量审核结论写回：一次事务写入多条 AI 结论，重复调用覆盖上一次 AI 结论。 */
    @PostMapping("/reviews/projects/{runProjectId}/conclusions")
    public ResponseEntity<Object> writeConclusions(@PathVariable Long runProjectId,
                                                   @RequestBody(required = false) DifyToolWriteService.ConclusionsRequest request,
                                                   @RequestHeader(value = TOKEN_HEADER, required = false) String tokenHeader,
                                                   @RequestHeader(value = "Authorization", required = false) String authorization) {
        ResponseEntity<Object> denied = authorizeWrite(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }
        try {
            return ResponseEntity.ok(writeService.writeConclusions(runProjectId,
                    request == null ? null : request.items(),
                    configProvider.current().writeOperator()));
        } catch (BizException e) {
            return writeError(e);
        }
    }

    private static String truncate(String text, int limit) {
        if (text == null) {
            return null;
        }
        if (limit <= 0) {
            return "";
        }
        return text.length() <= limit ? text : text.substring(0, limit);
    }

    private static List<String> parseKeywords(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        java.util.LinkedHashSet<String> keywords = new java.util.LinkedHashSet<>();
        for (String token : raw.split("[,，;；\\r\\n]+")) {
            String keyword = token == null ? "" : token.trim();
            if (!keyword.isEmpty() && keyword.length() <= 40) {
                keywords.add(keyword);
            }
            if (keywords.size() >= 20) {
                break;
            }
        }
        return List.copyOf(keywords);
    }

    private static Map<String, Object> contentMetrics(String text) {
        String normalized = text == null ? "" : text.replaceAll("\\s+", "");
        String[] segments = text == null ? new String[0]
                : text.split("[\\r\\n。！？!?；;]+");
        Map<String, Integer> counts = new LinkedHashMap<>();
        int sentenceCount = 0;
        int eligibleLength = 0;
        for (String segment : segments) {
            String sentence = segment.replaceAll("\\s+", "").trim();
            if (sentence.length() < 20) {
                continue;
            }
            sentenceCount++;
            eligibleLength += sentence.length();
            counts.merge(sentence, 1, Integer::sum);
        }
        int duplicatedLength = 0;
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (entry.getValue() > 1) {
                duplicatedLength += entry.getKey().length() * (entry.getValue() - 1);
            }
        }
        double duplicateRatio = eligibleLength == 0 ? 0D
                : Math.round(duplicatedLength * 10000D / eligibleLength) / 10000D;

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("charCount", normalized.length());
        metrics.put("sentenceCount", sentenceCount);
        metrics.put("duplicateSentenceRatio", duplicateRatio);
        return metrics;
    }

    private static List<Map<String, Object>> matchKeywords(String text, List<String> keywords) {
        List<Map<String, Object>> matches = new ArrayList<>();
        String source = text == null ? "" : text;
        for (String keyword : keywords) {
            int count = 0;
            int cursor = 0;
            List<String> snippets = new ArrayList<>();
            while (true) {
                int pos = source.indexOf(keyword, cursor);
                if (pos < 0) {
                    break;
                }
                count++;
                if (snippets.size() < 2) {
                    int start = Math.max(0, pos - 50);
                    int end = Math.min(source.length(), pos + keyword.length() + 70);
                    snippets.add(source.substring(start, end).replaceAll("\\s+", " ").trim());
                }
                cursor = pos + keyword.length();
            }
            Map<String, Object> match = new LinkedHashMap<>();
            match.put("keyword", keyword);
            match.put("found", count > 0);
            match.put("count", count);
            match.put("snippets", snippets);
            matches.add(match);
        }
        return matches;
    }

    /** 令牌校验：未配置返回 503，令牌不符返回 401；通过返回 null。 */
    private ResponseEntity<Object> authorize(String tokenHeader, String authorization) {
        DifyConfig config = configProvider.current();
        if (!config.toolEnabled()) {
            return ResponseEntity.status(503)
                    .body(Map.of("error", "Dify 工具接口未启用：请配置 dify.tool.token 或 DIFY_TOOL_TOKEN"));
        }
        String token = tokenHeader;
        if (token == null || token.isBlank()) {
            if (authorization != null && authorization.toLowerCase().startsWith(BEARER_PREFIX)) {
                token = authorization.substring(BEARER_PREFIX.length()).trim();
            }
        }
        if (token == null || token.isBlank()) {
            log.warn("Dify 工具接口缺少令牌");
            return ResponseEntity.status(401).body(Map.of("error", "缺少工具令牌"));
        }
        byte[] presented = token.trim().getBytes(StandardCharsets.UTF_8);
        boolean valid = false;
        for (String expected : config.acceptedToolTokens()) {
            valid |= MessageDigest.isEqual(presented,
                    expected.getBytes(StandardCharsets.UTF_8));
        }
        if (!valid) {
            log.warn("Dify 工具接口令牌校验失败");
            return ResponseEntity.status(401).body(Map.of("error", "工具令牌无效"));
        }
        return null;
    }

    /** 写接口额外校验总开关：默认关闭，需显式开启 dify.tool.write.enabled。 */
    private ResponseEntity<Object> authorizeWrite(String tokenHeader, String authorization) {
        ResponseEntity<Object> denied = authorize(tokenHeader, authorization);
        if (denied != null) {
            return denied;
        }
        if (!configProvider.current().writeEnabled()) {
            return ResponseEntity.status(503)
                    .body(Map.of("error", "Dify 工具写回未启用：请把参数 dify.tool.write.enabled 置为 true"));
        }
        return null;
    }

    /** 写回参数错误返回 400，对象不存在返回 404。 */
    private static ResponseEntity<Object> writeError(BizException e) {
        String message = e.getMessage() == null ? "写回失败" : e.getMessage();
        boolean missing = message.contains("不存在");
        return ResponseEntity.status(missing ? 404 : 400).body(Map.of("error", message));
    }

    private static String openApiDocument(String base) {
        return """
                {
                  "openapi": "3.0.1",
                  "info": {
                    "title": "专项债券审核平台 · Dify 工具",
                    "description": "供 Dify 自定义工具导入的接口，读接口只读业务数据；写接口默认关闭，需显式开启 dify.tool.write.enabled。",
                    "version": "1.5.0"
                  },
                  "servers": [{ "url": "%s" }],
                  "components": {
                    "securitySchemes": {
                      "toolToken": { "type": "apiKey", "in": "header", "name": "X-Dify-Tool-Token" }
                    }
                  },
                  "security": [{ "toolToken": [] }],
                  "paths": {
                    "/api/dify/tools/projects": {
                      "get": {
                        "operationId": "listProjects",
                        "summary": "项目查询",
                        "description": "按关键字匹配项目编码或名称，返回分页项目基础信息。",
                        "parameters": [
                          { "name": "keyword", "in": "query", "required": false, "schema": { "type": "string" }, "description": "项目编码或名称关键字" },
                          { "name": "page", "in": "query", "required": false, "schema": { "type": "integer", "default": 1 } },
                          { "name": "size", "in": "query", "required": false, "schema": { "type": "integer", "default": 10, "maximum": 50 } }
                        ],
                        "responses": {
                          "200": {
                            "description": "项目分页结果",
                            "content": { "application/json": { "schema": {
                              "type": "object",
                              "properties": {
                                "total": { "type": "integer" },
                                "items": { "type": "array", "items": { "type": "object", "properties": {
                                  "id": { "type": "integer" },
                                  "projectCode": { "type": "string" },
                                  "projectName": { "type": "string" },
                                  "region": { "type": "string" },
                                  "batch": { "type": "string" },
                                  "unit": { "type": "string" },
                                  "projectType": { "type": "string" },
                                  "fundField": { "type": "string" },
                                  "applyAmount": { "type": "number" },
                                  "materialCompleteness": { "type": ["integer", "null"] },
                                  "bondTerm": { "type": ["string", "null"] }
                                } } }
                              }
                            } } }
                          }
                        }
                      }
                    },
                    "/api/dify/tools/projects/{projectId}/indicators": {
                      "get": {
                        "operationId": "projectIndicators",
                        "summary": "项目指标值",
                        "description": "返回项目已提取的指标值、置信度与缺失原因。",
                        "parameters": [
                          { "name": "projectId", "in": "path", "required": true, "schema": { "type": "integer" } }
                        ],
                        "responses": {
                          "200": {
                            "description": "指标值列表",
                            "content": { "application/json": { "schema": {
                              "type": "object",
                              "properties": {
                                "projectId": { "type": "integer" },
                                "count": { "type": "integer" },
                                "items": { "type": "array", "items": { "type": "object", "properties": {
                                  "indicatorCode": { "type": "string" },
                                  "indicatorName": { "type": "string" },
                                  "roundNo": { "type": "integer" },
                                  "valueText": { "type": "string" },
                                  "unit": { "type": "string" },
                                  "confidence": { "type": "number" },
                                  "missingReason": { "type": "string" },
                                  "sourceDoc": { "type": "string" },
                                  "sourcePage": { "type": "integer" }
                                } } }
                              }
                            } } }
                          }
                        }
                      }
                    },
                    "/api/dify/tools/kb/search": {
                      "get": {
                        "operationId": "searchKnowledgeBase",
                        "summary": "知识库检索",
                        "description": "混合检索知识库片段，返回命中内容、出处与检索方式。",
                        "parameters": [
                          { "name": "query", "in": "query", "required": true, "schema": { "type": "string" } },
                          { "name": "libId", "in": "query", "required": false, "schema": { "type": "integer" }, "description": "知识库ID，缺省检索全部可见库" },
                          { "name": "topK", "in": "query", "required": false, "schema": { "type": "integer", "default": 5, "maximum": 20 } }
                        ],
                        "responses": {
                          "200": {
                            "description": "命中片段",
                            "content": { "application/json": { "schema": {
                              "type": "object",
                              "properties": {
                                "query": { "type": "string" },
                                "topK": { "type": "integer" },
                                "hitCount": { "type": "integer" },
                                "fragments": { "type": "array", "items": { "type": "object", "properties": {
                                  "docName": { "type": "string" },
                                  "libName": { "type": "string" },
                                  "pageNo": { "type": "integer" },
                                  "section": { "type": "string" },
                                  "content": { "type": "string" },
                                  "score": { "type": "number" },
                                  "method": { "type": "string" }
                                } } }
                              }
                            } } }
                          }
                        }
                      }
                    },
                    "/api/dify/tools/projects/{projectId}": {
                      "get": {
                        "operationId": "projectDetail",
                        "summary": "项目详情",
                        "description": "返回项目基本信息、投资与申报金额、建设情况，以及附件与申报条数。",
                        "parameters": [
                          { "name": "projectId", "in": "path", "required": true, "schema": { "type": "integer" } }
                        ],
                        "responses": {
                          "200": {
                            "description": "项目详情",
                            "content": { "application/json": { "schema": {
                              "type": "object",
                              "properties": {
                                "id": { "type": "integer" },
                                "projectCode": { "type": "string" },
                                "projectName": { "type": "string" },
                                "region": { "type": "string" },
                                "unit": { "type": "string" },
                                "dept": { "type": "string" },
                                "projectType": { "type": "string" },
                                "fundField": { "type": "string" },
                                "investAmount": { "type": "number" },
                                "applyAmount": { "type": "number" },
                                "bondTerm": { "type": "string" },
                                "buildStatus": { "type": "string" },
                                "startDate": { "type": "string" },
                                "annualCost": { "type": "string" },
                                "coverage": { "type": "string" },
                                "fileCount": { "type": "integer" },
                                "declareCount": { "type": "integer" },
                                "incomeCount": { "type": "integer" }
                              }
                            } } }
                          },
                          "404": { "description": "项目不存在" }
                        }
                      }
                    },
                    "/api/dify/tools/projects/{projectId}/materials": {
                      "get": {
                        "operationId": "projectMaterials",
                        "summary": "项目材料清单",
                        "description": "返回项目申报材料清单、必传与已上传标记，以及是否补齐。",
                        "parameters": [
                          { "name": "projectId", "in": "path", "required": true, "schema": { "type": "integer" } }
                        ],
                        "responses": {
                          "200": {
                            "description": "材料清单",
                            "content": { "application/json": { "schema": {
                              "type": "object",
                              "properties": {
                                "projectId": { "type": "integer" },
                                "projectName": { "type": "string" },
                                "requiredCount": { "type": "integer" },
                                "uploadedRequiredCount": { "type": "integer" },
                                "completed": { "type": "boolean" },
                                "count": { "type": "integer" },
                                "items": { "type": "array", "items": { "type": "object", "properties": {
                                  "fileId": { "type": "integer" },
                                  "fileName": { "type": "string" },
                                  "fileSize": { "type": "string" },
                                  "requiredFlag": { "type": "integer" },
                                  "uploadedFlag": { "type": "integer" }
                                } } }
                              }
                            } } }
                          },
                          "404": { "description": "项目不存在" }
                        }
                      }
                    },
                    "/api/dify/tools/projects/{projectId}/parsed-files": {
                      "get": {
                        "operationId": "projectParsedFiles",
                        "summary": "项目文件解析结果",
                        "description": "返回项目资料库中的真实解析文本摘要，以及文档解析任务状态、页数、切片数和印章数。",
                        "parameters": [
                          { "name": "projectId", "in": "path", "required": true, "schema": { "type": "integer" } },
                          { "name": "excerptChars", "in": "query", "required": false, "schema": { "type": "integer", "default": 800, "minimum": 0, "maximum": 4000 }, "description": "每份解析文本摘要的最大字符数" },
                          { "name": "keywords", "in": "query", "required": false, "schema": { "type": "string" }, "description": "逗号分隔的合规关键词；返回命中次数与上下文片段，最多 20 个" }
                        ],
                        "responses": {
                          "200": {
                            "description": "文件解析结果",
                            "content": { "application/json": { "schema": {
                              "type": "object",
                              "properties": {
                                "projectId": { "type": "integer" },
                                "projectName": { "type": "string" },
                                "libraryCount": { "type": "integer" },
                                "documentCount": { "type": "integer" },
                                "parseTaskCount": { "type": "integer" },
                                "items": { "type": "array", "items": { "type": "object", "properties": {
                                  "source": { "type": "string" },
                                  "docId": { "type": "integer" },
                                  "fileName": { "type": "string" },
                                  "pageCount": { "type": "integer" },
                                  "chunkCount": { "type": "integer" },
                                  "status": { "type": "string" },
                                  "textLength": { "type": "integer" },
                                  "excerpt": { "type": "string" }
                                } } },
                                "parseTasks": { "type": "array", "items": { "type": "object" } }
                              }
                            } } }
                          },
                          "404": { "description": "项目不存在" }
                        }
                      }
                    },
                    "/api/dify/tools/rules": {
                      "get": {
                        "operationId": "listRules",
                        "summary": "规则清单",
                        "description": "按关键字与状态返回审核规则目录（分组平铺），含分级、分析类型与版本。",
                        "parameters": [
                          { "name": "keyword", "in": "query", "required": false, "schema": { "type": "string" }, "description": "规则编码或名称关键字" },
                          { "name": "status", "in": "query", "required": false, "schema": { "type": "string" }, "description": "规则状态，如 EFFECTIVE" }
                        ],
                        "responses": {
                          "200": {
                            "description": "规则清单",
                            "content": { "application/json": { "schema": {
                              "type": "object",
                              "properties": {
                                "total": { "type": "integer" },
                                "effective": { "type": "integer" },
                                "count": { "type": "integer" },
                                "items": { "type": "array", "items": { "type": "object", "properties": {
                                  "id": { "type": "integer" },
                                  "code": { "type": "string" },
                                  "name": { "type": "string" },
                                  "l1": { "type": "string" },
                                  "l2": { "type": "string" },
                                  "analysisType": { "type": "string" },
                                  "ruleType": { "type": "string" },
                                  "status": { "type": "string" },
                                  "isKey": { "type": "integer" },
                                  "versionNo": { "type": "string" }
                                } } }
                              }
                            } } }
                          }
                        }
                      }
                    },
                    "/api/dify/tools/indicators": {
                      "get": {
                        "operationId": "listIndicators",
                        "summary": "指标定义",
                        "description": "返回指标口径、抽取方式、来源文档与启停状态，供编排判断应抽取哪些字段。",
                        "parameters": [
                          { "name": "keyword", "in": "query", "required": false, "schema": { "type": "string" }, "description": "指标编码或名称关键字" },
                          { "name": "category", "in": "query", "required": false, "schema": { "type": "string" }, "description": "指标分类" }
                        ],
                        "responses": {
                          "200": {
                            "description": "指标定义清单",
                            "content": { "application/json": { "schema": {
                              "type": "object",
                              "properties": {
                                "total": { "type": "integer" },
                                "enabled": { "type": "integer" },
                                "count": { "type": "integer" },
                                "items": { "type": "array", "items": { "type": "object", "properties": {
                                  "id": { "type": "integer" },
                                  "parentId": { "type": "integer" },
                                  "level": { "type": "integer" },
                                  "category": { "type": "string" },
                                  "code": { "type": "string" },
                                  "name": { "type": "string" },
                                  "extractMode": { "type": "string" },
                                  "fragmentMode": { "type": "string" },
                                  "fieldName": { "type": "string" },
                                  "docName": { "type": "string" },
                                  "status": { "type": "string" },
                                  "remark": { "type": "string" }
                                } } }
                              }
                            } } }
                          }
                        }
                      }
                    },
                    "/api/dify/tools/project-archive": {
                      "get": {
                        "operationId": "projectArchiveByQuery",
                        "summary": "项目档案明细（查询参数版）",
                        "description": "与路径版结果一致，projectId 通过查询参数传入，便于 Dify 首个节点在 PARAMS 中动态传值。",
                        "parameters": [
                          { "name": "projectId", "in": "query", "required": true, "schema": { "type": "integer" } }
                        ],
                        "responses": {
                          "200": { "description": "项目档案明细，字段同路径版" },
                          "404": { "description": "项目不存在" }
                        }
                      }
                    },
                    "/api/dify/tools/projects/{projectId}/archive": {
                      "get": {
                        "operationId": "projectArchive",
                        "summary": "项目档案明细",
                        "description": "返回项目基本信息，以及审批、收入、申报、档案记录与附件清单（超出上限时截断并标记）。",
                        "parameters": [
                          { "name": "projectId", "in": "path", "required": true, "schema": { "type": "integer" } }
                        ],
                        "responses": {
                          "200": {
                            "description": "项目档案明细",
                            "content": { "application/json": { "schema": {
                              "type": "object",
                              "properties": {
                                "id": { "type": "integer" },
                                "projectCode": { "type": "string" },
                                "projectName": { "type": "string" },
                                "applyAmount": { "type": "number" },
                                "approvalCount": { "type": "integer" },
                                "incomeCount": { "type": "integer" },
                                "declareCount": { "type": "integer" },
                                "recordCount": { "type": "integer" },
                                "fileCount": { "type": "integer" },
                                "truncated": { "type": "boolean" },
                                "approvals": { "type": "array", "items": { "type": "object", "properties": {
                                  "itemName": { "type": "string" },
                                  "docNo": { "type": "string" },
                                  "itemDate": { "type": "string" },
                                  "status": { "type": "string" }
                                } } },
                                "incomes": { "type": "array", "items": { "type": "object" } },
                                "declares": { "type": "array", "items": { "type": "object" } },
                                "records": { "type": "array", "items": { "type": "object" } },
                                "files": { "type": "array", "items": { "type": "object" } }
                              }
                            } } }
                          },
                          "404": { "description": "项目不存在" }
                        }
                      }
                    },
                    "/api/dify/tools/rules/{ruleId}": {
                      "get": {
                        "operationId": "ruleDetail",
                        "summary": "规则详情",
                        "description": "返回规则分类、分析类型、表达式、提示词与来源文档，供编排判定规则口径。",
                        "parameters": [
                          { "name": "ruleId", "in": "path", "required": true, "schema": { "type": "integer" } }
                        ],
                        "responses": {
                          "200": {
                            "description": "规则详情",
                            "content": { "application/json": { "schema": {
                              "type": "object",
                              "properties": {
                                "id": { "type": "integer" },
                                "code": { "type": "string" },
                                "name": { "type": "string" },
                                "analysisType": { "type": "string" },
                                "ruleType": { "type": "string" },
                                "status": { "type": "string" },
                                "expression": { "type": "string" },
                                "aiSystemPrompt": { "type": "string" },
                                "caseTotal": { "type": "integer" },
                                "sealItemCount": { "type": "integer" },
                                "ocrItemCount": { "type": "integer" }
                              }
                            } } }
                          },
                          "404": { "description": "规则不存在" }
                        }
                      }
                    },
                    "/api/dify/tools/indicators/{indicatorId}": {
                      "get": {
                        "operationId": "indicatorDetail",
                        "summary": "指标详情",
                        "description": "返回指标口径、抽取与切分方式、来源文档与提示词。",
                        "parameters": [
                          { "name": "indicatorId", "in": "path", "required": true, "schema": { "type": "integer" } }
                        ],
                        "responses": {
                          "200": {
                            "description": "指标详情",
                            "content": { "application/json": { "schema": {
                              "type": "object",
                              "properties": {
                                "id": { "type": "integer" },
                                "code": { "type": "string" },
                                "name": { "type": "string" },
                                "category": { "type": "string" },
                                "extractMode": { "type": "string" },
                                "fragmentMode": { "type": "string" },
                                "fieldName": { "type": "string" },
                                "docName": { "type": "string" },
                                "status": { "type": "string" }
                              }
                            } } }
                          },
                          "404": { "description": "指标不存在" }
                        }
                      }
                    },
                    "/api/dify/tools/tasks": {
                      "get": {
                        "operationId": "listTasks",
                        "summary": "任务清单",
                        "description": "按关键字与发布状态分页返回审核任务。",
                        "parameters": [
                          { "name": "keyword", "in": "query", "required": false, "schema": { "type": "string" } },
                          { "name": "publishStatus", "in": "query", "required": false, "schema": { "type": "string" } },
                          { "name": "page", "in": "query", "required": false, "schema": { "type": "integer", "default": 1 } },
                          { "name": "size", "in": "query", "required": false, "schema": { "type": "integer", "default": 10, "maximum": 50 } }
                        ],
                        "responses": {
                          "200": {
                            "description": "任务分页结果",
                            "content": { "application/json": { "schema": {
                              "type": "object",
                              "properties": {
                                "total": { "type": "integer" },
                                "count": { "type": "integer" },
                                "items": { "type": "array", "items": { "type": "object", "properties": {
                                  "id": { "type": "integer" },
                                  "name": { "type": "string" },
                                  "batch": { "type": "string" },
                                  "publishStatus": { "type": "string" },
                                  "execStatus": { "type": "string" },
                                  "projectCount": { "type": "integer" },
                                  "execRound": { "type": "string" }
                                } } }
                              }
                            } } }
                          }
                        }
                      }
                    },
                    "/api/dify/tools/tasks/{taskId}": {
                      "get": {
                        "operationId": "taskDetail",
                        "summary": "任务详情",
                        "description": "返回任务基础信息与分配项目编号（超出上限时截断）。",
                        "parameters": [
                          { "name": "taskId", "in": "path", "required": true, "schema": { "type": "integer" } }
                        ],
                        "responses": {
                          "200": {
                            "description": "任务详情",
                            "content": { "application/json": { "schema": {
                              "type": "object",
                              "properties": {
                                "id": { "type": "integer" },
                                "name": { "type": "string" },
                                "publishStatus": { "type": "string" },
                                "execStatus": { "type": "string" },
                                "projectCount": { "type": "integer" },
                                "projectIdCount": { "type": "integer" },
                                "projectIds": { "type": "array", "items": { "type": "integer" } },
                                "projectIdsTruncated": { "type": "boolean" }
                              }
                            } } }
                          },
                          "404": { "description": "任务不存在" }
                        }
                      }
                    },
                    "/api/dify/tools/task-runs/{runId}": {
                      "get": {
                        "operationId": "taskRunDetail",
                        "summary": "执行轮次明细",
                        "description": "返回轮次统计与该轮内各项目的执行、风险与复核状态。",
                        "parameters": [
                          { "name": "runId", "in": "path", "required": true, "schema": { "type": "integer" } }
                        ],
                        "responses": {
                          "200": {
                            "description": "执行轮次明细",
                            "content": { "application/json": { "schema": {
                              "type": "object",
                              "properties": {
                                "runId": { "type": "integer" },
                                "taskId": { "type": "integer" },
                                "roundNo": { "type": "integer" },
                                "status": { "type": "string" },
                                "engine": { "type": "string" },
                                "totalCount": { "type": "integer" },
                                "passCount": { "type": "integer" },
                                "failCount": { "type": "integer" },
                                "insufficientCount": { "type": "integer" },
                                "projectCount": { "type": "integer" },
                                "projects": { "type": "array", "items": { "type": "object" } }
                              }
                            } } }
                          },
                          "404": { "description": "执行轮次不存在" }
                        }
                      }
                    },
                    "/api/dify/tools/reviews/projects/{runProjectId}": {
                      "get": {
                        "operationId": "reviewProjectDetail",
                        "summary": "复核明细",
                        "description": "返回审核项结论、依据、定位与人工确认状态，以及项目复核进度。",
                        "parameters": [
                          { "name": "runProjectId", "in": "path", "required": true, "schema": { "type": "integer" } }
                        ],
                        "responses": {
                          "200": {
                            "description": "复核明细",
                            "content": { "application/json": { "schema": {
                              "type": "object",
                              "properties": {
                                "runProjectId": { "type": "integer" },
                                "projectId": { "type": "integer" },
                                "projectName": { "type": "string" },
                                "reviewStatus": { "type": "string" },
                                "itemTotal": { "type": "integer" },
                                "confirmedCount": { "type": "integer" },
                                "count": { "type": "integer" },
                                "items": { "type": "array", "items": { "type": "object", "properties": {
                                  "itemId": { "type": "integer" },
                                  "ruleCode": { "type": "string" },
                                  "conclusion": { "type": "string" },
                                  "basis": { "type": "string" },
                                  "confirmed": { "type": "integer" }
                                } } }
                              }
                            } } }
                          },
                          "404": { "description": "复核项目不存在" }
                        }
                      }
                    },
                    "/api/dify/tools/reports/{reportId}": {
                      "get": {
                        "operationId": "reportDetail",
                        "summary": "报告详情",
                        "description": "返回报告结论、审核项与正文摘要（正文按字符数截断，不含 PDF 二进制）。",
                        "parameters": [
                          { "name": "reportId", "in": "path", "required": true, "schema": { "type": "integer" } },
                          { "name": "contentChars", "in": "query", "required": false, "schema": { "type": "integer", "default": 4000, "maximum": 20000 } }
                        ],
                        "responses": {
                          "200": {
                            "description": "报告详情",
                            "content": { "application/json": { "schema": {
                              "type": "object",
                              "properties": {
                                "id": { "type": "integer" },
                                "reportNo": { "type": "string" },
                                "projectName": { "type": "string" },
                                "conclusion": { "type": "string" },
                                "riskLevel": { "type": "string" },
                                "status": { "type": "string" },
                                "itemCount": { "type": "integer" },
                                "contentChars": { "type": "integer" },
                                "contentTruncated": { "type": "boolean" },
                                "contentExcerpt": { "type": "string" }
                              }
                            } } }
                          },
                          "404": { "description": "报告不存在" }
                        }
                      }
                    },
                    "/api/dify/tools/projects/{projectId}/indicator-values": {
                      "post": {
                        "operationId": "writeProjectIndicators",
                        "summary": "指标值写回",
                        "description": "把工作流提取的指标值写回项目；同一指标覆盖最新一条，人工修正值不被覆盖。需开启 dify.tool.write.enabled。",
                        "parameters": [
                          { "name": "projectId", "in": "path", "required": true, "schema": { "type": "integer" } }
                        ],
                        "requestBody": {
                          "required": true,
                          "content": { "application/json": { "schema": {
                            "type": "object",
                            "properties": {
                              "runId": { "type": "integer", "description": "任务运行轮次ID，可选" },
                              "roundNo": { "type": "integer", "description": "轮次号，可选" },
                              "items": { "type": "array", "maxItems": 200, "items": { "type": "object", "properties": {
                                "indicatorCode": { "type": "string" },
                                "valueText": { "type": "string" },
                                "unit": { "type": "string" },
                                "sourceDoc": { "type": "string" },
                                "sourcePage": { "type": "integer" },
                                "sourceFragment": { "type": "string" },
                                "confidence": { "type": "number" },
                                "missingReason": { "type": "string" }
                              }, "required": ["indicatorCode"] } }
                            },
                            "required": ["items"]
                          } } }
                        },
                        "responses": {
                          "200": { "description": "写回结果：written / skipped / items[status]" },
                          "400": { "description": "参数不完整" },
                          "404": { "description": "项目不存在" },
                          "503": { "description": "写回开关未开启" }
                        }
                      }
                    },
                    "/api/dify/tools/reviews/projects/{runProjectId}/items/{itemId}/conclusion": {
                      "post": {
                        "operationId": "writeReviewItemConclusion",
                        "summary": "单条审核结论写回",
                        "description": "写入指定审核项的 AI 结论与依据；不修改人工确认字段，项目已完成复核时拒绝。",
                        "parameters": [
                          { "name": "runProjectId", "in": "path", "required": true, "schema": { "type": "integer" } },
                          { "name": "itemId", "in": "path", "required": true, "schema": { "type": "integer" } }
                        ],
                        "requestBody": {
                          "required": true,
                          "content": { "application/json": { "schema": {
                            "type": "object",
                            "properties": {
                              "conclusion": { "type": "string", "description": "PASS / FAIL / INSUFFICIENT" },
                              "basis": { "type": "string" },
                              "hint": { "type": "string" },
                              "summary": { "type": "string" },
                              "locationFile": { "type": "string" },
                              "locationField": { "type": "string" },
                              "riskLevel": { "type": "string", "description": "LOW / MID / HIGH" }
                            }
                          } } }
                        },
                        "responses": {
                          "200": { "description": "写回结果" },
                          "400": { "description": "参数不完整或项目已复核完成" },
                          "404": { "description": "复核项目不存在" },
                          "503": { "description": "写回开关未开启" }
                        }
                      }
                    },
                    "/api/dify/tools/reviews/projects/{runProjectId}/conclusions": {
                      "post": {
                        "operationId": "writeReviewConclusions",
                        "summary": "批量审核结论写回",
                        "description": "批量写入同一复核项目下多条审核项的 AI 结论；重复调用覆盖上一次 AI 结论，不推进复核状态。",
                        "parameters": [
                          { "name": "runProjectId", "in": "path", "required": true, "schema": { "type": "integer" } }
                        ],
                        "requestBody": {
                          "required": true,
                          "content": { "application/json": { "schema": {
                            "type": "object",
                            "properties": {
                              "items": { "type": "array", "maxItems": 200, "items": { "type": "object", "properties": {
                                "itemId": { "type": "integer" },
                                "conclusion": { "type": "string" },
                                "basis": { "type": "string" },
                                "hint": { "type": "string" },
                                "summary": { "type": "string" },
                                "locationFile": { "type": "string" },
                                "locationField": { "type": "string" },
                                "riskLevel": { "type": "string" }
                              }, "required": ["itemId"] } }
                            },
                            "required": ["items"]
                          } } }
                        },
                        "responses": {
                          "200": { "description": "写回结果：written / skipped / items[status]" },
                          "400": { "description": "参数不完整或项目已复核完成" },
                          "404": { "description": "复核项目不存在" },
                          "503": { "description": "写回开关未开启" }
                        }
                      }
                    }
                  }
                }
                """.formatted(base.replace("\\", "\\\\").replace("\"", "\\\""));
    }
}
