package cn.com.css.biz.dify;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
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
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
 * 数据范围沿用当前租户上下文（无登录态时回落默认租户），只读、不可写。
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
    private final KbService kbService;
    private final BizKbLibMapper kbLibMapper;
    private final BizKbDocMapper kbDocMapper;
    private final BizParseTaskMapper parseTaskMapper;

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

    private static String openApiDocument(String base) {
        return """
                {
                  "openapi": "3.0.1",
                  "info": {
                    "title": "专项债券审核平台 · Dify 工具",
                    "description": "供 Dify 自定义工具导入的只读接口，请求头需携带 X-Dify-Tool-Token。",
                    "version": "1.2.0"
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
                    }
                  }
                }
                """.formatted(base.replace("\\", "\\\\").replace("\"", "\\\""));
    }
}
