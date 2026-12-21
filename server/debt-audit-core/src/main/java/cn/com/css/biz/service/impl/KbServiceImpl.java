package cn.com.css.biz.service.impl;

import cn.com.css.biz.ai.component.EmbeddingClient;
import cn.com.css.biz.ai.component.VectorIndexClient;
import cn.com.css.biz.dto.KbCreateLibRequest;
import cn.com.css.biz.dto.KbReindexVO;
import cn.com.css.biz.dto.KbSearchBatchItemVO;
import cn.com.css.biz.dto.KbSearchBatchRequest;
import cn.com.css.biz.dto.KbSearchBatchVO;
import cn.com.css.biz.dto.KbSearchCacheStatsVO;
import cn.com.css.biz.dto.KbSearchResultVO;
import cn.com.css.biz.dto.KbSliceStrategyRequest;
import cn.com.css.biz.dto.KbUpdateLibRequest;
import cn.com.css.biz.dto.SlicePreviewItemVO;
import cn.com.css.biz.dto.SlicePreviewRequest;
import cn.com.css.biz.dto.SlicePreviewVO;
import cn.com.css.biz.dto.SliceStrategy;
import cn.com.css.biz.dto.SliceStrategyVO;
import cn.com.css.biz.entity.BizKbChunk;
import cn.com.css.biz.entity.BizKbDoc;
import cn.com.css.biz.entity.BizKbLib;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.mapper.BizKbChunkMapper;
import cn.com.css.biz.mapper.BizKbDocMapper;
import cn.com.css.biz.mapper.BizKbLibMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.service.ChunkSplitter.ChunkSlice;
import cn.com.css.biz.service.ChunkSplitter;
import cn.com.css.biz.service.KbSearchCacheService;
import cn.com.css.biz.service.KbService;
import cn.com.css.biz.service.KbVisibilityService;
import cn.com.css.biz.service.SliceStrategyService;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * {@link KbService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class KbServiceImpl implements KbService {

    private static final Logger log = LoggerFactory.getLogger(KbService.class);



    private static final String PARSE_UPLOADER = "解析服务";

    /** 库级切片策略：内置预设 + CUSTOM（自定义参数） */
    private static final List<String> SLICE_STRATEGIES = List.of(
            "PARAGRAPH", "HEADING", "CLAUSE", "QA", "TABLE", "FIXED", "CUSTOM");
    private static final String SLICE_CUSTOM = "CUSTOM";

    /** 正文入库上限（字符） */
    private static final int MAX_CONTENT_CHARS = 2_000_000;
    /** 预览返回的片段条数与单条内容截断长度 */
    private static final int PREVIEW_LIMIT = 50;
    private static final int PREVIEW_CONTENT_CHARS = 200;

    /** 混合检索权重：向量为主，关键词补充字面命中 */
    private static final double WEIGHT_VECTOR = 0.7;
    private static final double WEIGHT_KEYWORD = 0.3;
    /** 单次检索参与打分的候选片段上限（演示规模内存计算；生产建议接 ANN 索引） */
    private static final int CANDIDATE_LIMIT = 200;
    /** 向量库召回条数相对返回条数的放大倍数，留出融合排序余量 */
    private static final int VECTOR_RECALL_FACTOR = 10;
    /** 单次批量检索最大查询条数 */
    private static final int MAX_BATCH_QUERIES = 20;


    private final BizKbLibMapper libMapper;
    private final BizKbDocMapper docMapper;
    private final BizKbChunkMapper chunkMapper;
    private final EmbeddingClient embeddingClient;
    private final ObjectMapper objectMapper;
    private final SliceStrategyService sliceStrategyService;
    private final ChunkSplitter chunkSplitter;
    private final TransactionTemplate transactionTemplate;
    private final KbSearchCacheService searchCacheService;
    private final KbVisibilityService visibilityService;
    private final BizProjectMapper projectMapper;
    private final VectorIndexClient vectorIndexClient;

    @Override
    public List<BizKbLib> libs() {
        List<BizKbLib> all = libMapper.selectList(new LambdaQueryWrapper<BizKbLib>().orderByAsc(BizKbLib::getId));
        if (visibilityService.isAdmin()) {
            return all;
        }
        Set<Long> projectIds = visibilityService.visibleProjectIds();
        return all.stream()
                .filter(lib -> !KbVisibilityService.SCOPE_PROJECT.equalsIgnoreCase(lib.getScope())
                        || (lib.getProjectId() != null && projectIds.contains(lib.getProjectId())))
                .toList();
    }

    /**
     * 项目级知识库定位：scope=PROJECT 且归属指定项目的启用库，多个时取 ID 最小者；
     * 不做可见性校验，供解析回填等无登录态场景使用。
     */
    private BizKbLib projectLib(Long projectId) {
        if (projectId == null) {
            return null;
        }
        List<BizKbLib> libs = libMapper.selectList(new LambdaQueryWrapper<BizKbLib>()
                .eq(BizKbLib::getScope, KbVisibilityService.SCOPE_PROJECT)
                .eq(BizKbLib::getProjectId, projectId)
                .eq(BizKbLib::getStatus, "ENABLED")
                .orderByAsc(BizKbLib::getId));
        return libs.isEmpty() ? null : libs.get(0);
    }

    @Override
    public BizKbLib visibleProjectLib(Long projectId) {
        BizKbLib lib = projectLib(projectId);
        return lib != null && visibilityService.canSee(lib) ? lib : null;
    }


    @Transactional
    @Override
    public ProjectLibResult ensureProjectLib(Long projectId, String preferredName) {
        if (projectId == null) {
            throw new BizException("缺少项目标识，无法准备项目知识库");
        }
        BizProject project = projectMapper.selectById(projectId);
        if (project == null) {
            throw new BizException("项目不存在，无法准备项目知识库：" + projectId);
        }
        BizKbLib existing = projectLib(projectId);
        if (existing != null) {
            return new ProjectLibResult(existing, false);
        }
        String base = preferredName == null || preferredName.isBlank()
                ? project.getProjectName() + "-项目知识库" : preferredName.trim();
        BizKbLib lib = new BizKbLib();
        lib.setName(uniqueLibName(base, projectId));
        // 项目库统一挂在当前租户的「项目知识库」分组下，避免侧边栏出现游离顶级项。
        lib.setParentId(projectRootLib().getId());
        lib.setType("项目");
        lib.setDescription("项目材料解析与规则研判使用的项目级知识库");
        lib.setStatus("ENABLED");
        lib.setScope(KbVisibilityService.SCOPE_PROJECT);
        lib.setProjectId(projectId);
        lib.setFileCount(0);
        lib.setChunkCount(0);
        lib.setCreateTime(LocalDateTime.now());
        lib.setUpdateTime(LocalDateTime.now());
        libMapper.insert(lib);
        return new ProjectLibResult(lib, true);
    }

    /** 库名去重：同名已存在时追加项目标识与序号，避免与全局库或其他项目库重名。 */
    private String uniqueLibName(String base, Long projectId) {
        String name = base;
        int index = 1;
        Long exists = libMapper.selectCount(new LambdaQueryWrapper<BizKbLib>().eq(BizKbLib::getName, name));
        while (exists != null && exists > 0) {
            index++;
            name = base + "（项目" + projectId + (index > 2 ? "-" + index : "") + "）";
            exists = libMapper.selectCount(new LambdaQueryWrapper<BizKbLib>().eq(BizKbLib::getName, name));
        }
        return name;
    }

    @Override
    public List<BizKbDoc> docs(Long libId, String keyword, String status) {
        List<Long> scope;
        if (libId != null) {
            visibilityService.requireVisible(libMapper.selectById(libId));
            scope = List.of(libId);
        } else {
            scope = visibilityService.visibleLibIdsOrNull();
            if (scope != null && scope.isEmpty()) {
                return List.of();
            }
        }
        return docMapper.selectList(new LambdaQueryWrapper<BizKbDoc>()
                .in(scope != null, BizKbDoc::getLibId, scope)
                .eq(status != null && !status.isBlank(), BizKbDoc::getStatus, status)
                .like(keyword != null && !keyword.isBlank(), BizKbDoc::getDocName, keyword)
                .orderByDesc(BizKbDoc::getCreateTime)
                .orderByDesc(BizKbDoc::getId));
    }

    @Transactional
    @Override
    public BizKbLib createLib(KbCreateLibRequest request) {
        Long exists = libMapper.selectCount(new LambdaQueryWrapper<BizKbLib>()
                .eq(BizKbLib::getName, request.getName().trim()));
        if (exists != null && exists > 0) {
            throw new BizException("知识库名称已存在");
        }
        String scope = request.getScope() == null || request.getScope().isBlank()
                ? KbVisibilityService.SCOPE_GLOBAL : request.getScope().trim().toUpperCase();
        if (!KbVisibilityService.SCOPE_GLOBAL.equals(scope) && !KbVisibilityService.SCOPE_PROJECT.equals(scope)) {
            throw new BizException("知识库归属仅支持 GLOBAL 或 PROJECT");
        }
        Long projectId = null;
        if (KbVisibilityService.SCOPE_PROJECT.equals(scope)) {
            projectId = request.getProjectId();
            if (projectId == null || projectMapper.selectById(projectId) == null) {
                throw new BizException("请选择有效的归属项目");
            }
            if (!visibilityService.isAdmin() && !visibilityService.visibleProjectIds().contains(projectId)) {
                throw new BizException("仅项目成员可创建该项目的知识库");
            }
        }
        Long parentId;
        if (KbVisibilityService.SCOPE_PROJECT.equals(scope)) {
            // 项目级知识库固定归属「项目知识库」分组，忽略前端传入的其他父节点。
            parentId = projectRootLib().getId();
        } else {
            parentId = request.getParentId() == null ? 0L : request.getParentId();
            if (parentId > 0 && libMapper.selectById(parentId) == null) {
                throw new BizException("上级知识库不存在");
            }
        }
        BizKbLib lib = new BizKbLib();
        lib.setName(request.getName().trim());
        lib.setParentId(parentId);
        lib.setType(request.getType());
        lib.setDescription(request.getDescription());
        lib.setStatus("ENABLED");
        lib.setScope(scope);
        lib.setProjectId(projectId);
        lib.setRegionCodes(normalizeRegions(request.getRegionCodes()));
        String sliceStrategy = normalizeSliceStrategy(request.getSliceStrategy());
        lib.setSliceStrategy(sliceStrategy);
        lib.setSliceConfig(normalizeSliceConfig(sliceStrategy, request.getSliceConfig()));
        lib.setFileCount(0);
        lib.setChunkCount(0);
        lib.setCreateTime(LocalDateTime.now());
        lib.setUpdateTime(LocalDateTime.now());
        libMapper.insert(lib);
        return lib;
    }

    @Transactional
    @Override
    public BizKbLib updateSliceStrategy(Long libId, KbSliceStrategyRequest request) {
        BizKbLib lib = libMapper.selectById(libId);
        if (lib == null) {
            throw new BizException("知识库不存在");
        }
        visibilityService.requireVisible(lib);
        String strategy = normalizeSliceStrategy(request.getSliceStrategy());
        String config = normalizeSliceConfig(strategy, request.getSliceConfig());
        lib.setSliceStrategy(strategy);
        lib.setSliceConfig(config);
        lib.setUpdateTime(LocalDateTime.now());
        // 显式更新两列，保证选择「沿用全局」时能把策略与参数清空
        libMapper.updateSliceStrategy(libId, strategy, config);
        searchCacheService.invalidate(libId);
        return lib;
    }

    @Transactional
    @Override
    public BizKbLib updateLib(Long libId, KbUpdateLibRequest request) {
        BizKbLib lib = libMapper.selectById(libId);
        if (lib == null) {
            throw new BizException("知识库不存在");
        }
        visibilityService.requireVisible(lib);
        String name = request.getName() == null ? "" : request.getName().trim();
        if (name.isEmpty()) {
            throw new BizException("请输入知识库名称");
        }
        Long duplicated = libMapper.selectCount(new LambdaQueryWrapper<BizKbLib>()
                .eq(BizKbLib::getName, name)
                .ne(BizKbLib::getId, libId));
        if (duplicated != null && duplicated > 0) {
            throw new BizException("知识库名称已存在");
        }
        Long parentId;
        if (KbVisibilityService.SCOPE_PROJECT.equalsIgnoreCase(lib.getScope())) {
            // 编辑项目库时同样固定在「项目知识库」分组下，避免被调整为顶级库。
            parentId = projectRootLib().getId();
        } else {
            parentId = request.getParentId() == null ? 0L : request.getParentId();
            if (parentId.equals(libId)) {
                throw new BizException("上级知识库不能选择自身");
            }
            if (parentId > 0 && libMapper.selectById(parentId) == null) {
                throw new BizException("上级知识库不存在");
            }
        }
        String sliceStrategy = normalizeSliceStrategy(request.getSliceStrategy());
        String sliceConfig = normalizeSliceConfig(sliceStrategy, request.getSliceConfig());
        // 显式 set 全部可编辑列，保证清空说明、区划或切片策略时能落库
        libMapper.update(null, new LambdaUpdateWrapper<BizKbLib>()
                .eq(BizKbLib::getId, libId)
                .set(BizKbLib::getName, name)
                .set(BizKbLib::getParentId, parentId)
                .set(BizKbLib::getType, request.getType())
                .set(BizKbLib::getDescription, request.getDescription())
                .set(BizKbLib::getRegionCodes, normalizeRegions(request.getRegionCodes()))
                .set(BizKbLib::getSliceStrategy, sliceStrategy)
                .set(BizKbLib::getSliceConfig, sliceConfig)
                .set(BizKbLib::getUpdateTime, LocalDateTime.now()));
        searchCacheService.invalidate(libId);
        return libMapper.selectById(libId);
    }

    @Transactional
    @Override
    public BizKbLib updateStatus(Long libId, String status) {
        BizKbLib lib = libMapper.selectById(libId);
        if (lib == null) {
            throw new BizException("知识库不存在");
        }
        visibilityService.requireVisible(lib);
        String target = status == null ? "" : status.trim().toUpperCase();
        if (!"ENABLED".equals(target) && !"DISABLED".equals(target)) {
            throw new BizException("知识库状态仅支持 ENABLED 或 DISABLED");
        }
        libMapper.update(null, new LambdaUpdateWrapper<BizKbLib>()
                .eq(BizKbLib::getId, libId)
                .set(BizKbLib::getStatus, target)
                .set(BizKbLib::getUpdateTime, LocalDateTime.now()));
        // 状态变化影响检索范围，清空两级缓存避免返回停用库的历史结果
        searchCacheService.clear();
        return libMapper.selectById(libId);
    }

    /** 区划归一：去空、去重、逗号拼接，最长 200 字符 */
    private String normalizeRegions(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        for (String seg : raw.split("[,，]")) {
            String item = seg.trim();
            if (!item.isEmpty() && !parts.contains(item)) {
                parts.add(item);
            }
        }
        if (parts.isEmpty()) {
            return null;
        }
        String joined = String.join(",", parts);
        if (joined.length() > 200) {
            throw new BizException("所属区划最多 200 个字符");
        }
        return joined;
    }

    /** 切片策略校验：内置预设或 CUSTOM，空表示沿用全局 */
    private String normalizeSliceStrategy(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim().toUpperCase();
        if (!SLICE_STRATEGIES.contains(value)) {
            throw new BizException("切片策略仅支持 " + String.join(" / ", SLICE_STRATEGIES));
        }
        return value;
    }

    /** 自定义切片参数校验与归一：仅 CUSTOM 保存配置，其它策略忽略 */
    private String normalizeSliceConfig(String strategy, String raw) {
        if (!SLICE_CUSTOM.equals(strategy)) {
            return null;
        }
        if (raw == null || raw.isBlank()) {
            throw new BizException("自定义切片需填写切片参数");
        }
        try {
            JsonNode node = objectMapper.readTree(raw);
            if (node == null || !node.isObject()) {
                throw new BizException("自定义切片参数格式不正确");
            }
            JsonNode sizeNode = node.get("chunkSize");
            if (sizeNode == null || !sizeNode.canConvertToInt()) {
                throw new BizException("自定义切片需填写片段长度");
            }
            int size = sizeNode.asInt();
            if (size < SliceStrategyService.CHUNK_SIZE_MIN || size > SliceStrategyService.CHUNK_SIZE_MAX) {
                throw new BizException("片段长度需在 " + SliceStrategyService.CHUNK_SIZE_MIN
                        + "-" + SliceStrategyService.CHUNK_SIZE_MAX + " 之间");
            }
            int overlap = node.hasNonNull("overlap") ? node.get("overlap").asInt() : 0;
            if (overlap < 0 || overlap > size / 2) {
                throw new BizException("重叠字符需在 0-" + (size / 2) + " 之间");
            }
            boolean heading = node.hasNonNull("headingDetect") && node.get("headingDetect").asBoolean();
            ObjectNode normalized = objectMapper.createObjectNode();
            normalized.put("chunkSize", size);
            normalized.put("overlap", overlap);
            normalized.put("headingDetect", heading);
            if (node.hasNonNull("sectionMax")) {
                int sectionMax = node.get("sectionMax").asInt();
                if (sectionMax < SliceStrategyService.SECTION_MAX_MIN
                        || sectionMax > SliceStrategyService.SECTION_MAX_MAX) {
                    throw new BizException("章节标题长度需在 " + SliceStrategyService.SECTION_MAX_MIN
                            + "-" + SliceStrategyService.SECTION_MAX_MAX + " 之间");
                }
                normalized.put("sectionMax", sectionMax);
            }
            if (node.hasNonNull("tableMax")) {
                int tableMax = node.get("tableMax").asInt();
                if (tableMax < SliceStrategyService.TABLE_MAX_MIN
                        || tableMax > SliceStrategyService.TABLE_MAX_MAX) {
                    throw new BizException("表格片段上限需在 " + SliceStrategyService.TABLE_MAX_MIN
                            + "-" + SliceStrategyService.TABLE_MAX_MAX + " 之间");
                }
                normalized.put("tableMax", tableMax);
            }
            String json = objectMapper.writeValueAsString(normalized);
            if (json.length() > 500) {
                throw new BizException("自定义切片参数过长");
            }
            return json;
        } catch (JsonProcessingException e) {
            throw new BizException("自定义切片参数格式不正确");
        }
    }

    /** 库级切片策略：内置预设直接给出参数，CUSTOM 读取库配置，其它沿用全局 */
    private SliceStrategy resolveStrategy(BizKbLib lib, SliceStrategy base) {
        String code = lib.getSliceStrategy();
        if (code == null || code.isBlank()) {
            return base;
        }
        return switch (code) {
            case "PARAGRAPH" -> new SliceStrategy(512, 64, base.sectionMax(), base.tableMax(), false);
            case "HEADING" -> new SliceStrategy(600, 80, base.sectionMax(), base.tableMax(), true);
            case "CLAUSE" -> new SliceStrategy(400, 40, 30, 800, true);
            case "QA" -> new SliceStrategy(300, 30, 20, 600, false);
            case "TABLE" -> new SliceStrategy(700, 70, base.sectionMax(), 3000, true);
            case "FIXED" -> new SliceStrategy(800, 0, base.sectionMax(), base.tableMax(), false);
            case "CUSTOM" -> customStrategy(lib.getSliceConfig(), base);
            default -> base;
        };
    }

    private SliceStrategy customStrategy(String json, SliceStrategy base) {
        if (json == null || json.isBlank()) {
            return base;
        }
        try {
            JsonNode node = objectMapper.readTree(json);
            Integer size = node.hasNonNull("chunkSize") ? node.get("chunkSize").asInt() : null;
            Integer overlap = node.hasNonNull("overlap") ? node.get("overlap").asInt() : null;
            Integer sectionMax = node.hasNonNull("sectionMax") ? node.get("sectionMax").asInt() : null;
            Integer tableMax = node.hasNonNull("tableMax") ? node.get("tableMax").asInt() : null;
            Boolean heading = node.hasNonNull("headingDetect") ? node.get("headingDetect").asBoolean() : null;
            return sliceStrategyService.normalize(size, overlap, sectionMax, tableMax, heading);
        } catch (JsonProcessingException e) {
            return base;
        }
    }

    @Transactional
    @Override
    public BizKbDoc upload(Long libId, MultipartFile file, String uploader) {
        BizKbLib lib = libMapper.selectById(libId);
        if (lib == null) {
            throw new BizException("知识库不存在");
        }
        visibilityService.requireVisible(lib);
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择要上传的文件");
        }
        BizKbDoc doc = new BizKbDoc();
        doc.setLibId(libId);
        doc.setDocName(file.getOriginalFilename());
        doc.setFileType(fileType(file.getOriginalFilename()));
        doc.setFileSize(sizeText(file.getSize()));
        doc.setPageCount(0);
        doc.setChunkCount(0);
        doc.setContentText(readTextContent(file));
        doc.setStatus(BizKbDoc.STATUS_PENDING);
        doc.setSourceType("UPLOAD");
        doc.setUploader(uploader);
        doc.setCreateTime(LocalDateTime.now());
        docMapper.insert(doc);
        lib.setFileCount((lib.getFileCount() == null ? 0 : lib.getFileCount()) + 1);
        lib.setUpdateTime(LocalDateTime.now());
        libMapper.updateById(lib);
        return doc;
    }

    @Transactional
    @Override
    public BizKbDoc index(Long docId) {
        BizKbDoc doc = docMapper.selectById(docId);
        if (doc == null) {
            throw new BizException("知识库文档不存在");
        }
        chunkMapper.delete(new LambdaQueryWrapper<BizKbChunk>().eq(BizKbChunk::getDocId, docId));
        int oldChunks = doc.getChunkCount() == null ? 0 : doc.getChunkCount();
        String title = doc.getDocName().replaceAll("\\.[^.]+$", "");
        SliceStrategy strategy = sliceStrategyService.current();
        BizKbLib libConfig = libMapper.selectById(doc.getLibId());
        if (libConfig != null) {
            strategy = resolveStrategy(libConfig, strategy);
        }
        boolean hasText = doc.getContentText() != null && !doc.getContentText().isBlank();
        List<ChunkSlice> slices = hasText ? chunkSplitter.split(doc.getContentText(), strategy) : List.of();
        if (slices.isEmpty()) {
            slices = templateSlices(title);
        }
        List<List<Double>> vectors = embedAll(slices.stream().map(ChunkSlice::content).toList(), docId);
        List<VectorIndexClient.Point> points = new ArrayList<>();
        for (int i = 0; i < slices.size(); i++) {
            ChunkSlice slice = slices.get(i);
            BizKbChunk chunk = new BizKbChunk();
            chunk.setDocId(docId);
            chunk.setLibId(doc.getLibId());
            chunk.setChunkNo(i + 1);
            chunk.setPageNo(slice.pageNo());
            chunk.setSection(slice.section());
            chunk.setChunkType(slice.type());
            chunk.setContent(slice.content());
            chunk.setCharCount(slice.content().length());
            if (vectors != null) {
                chunk.setEmbedding(toJson(vectors.get(i)));
                chunk.setEmbedModel(embeddingClient.model());
            }
            chunk.setCreateTime(LocalDateTime.now());
            chunkMapper.insert(chunk);
            if (vectors != null && chunk.getId() != null) {
                points.add(new VectorIndexClient.Point(chunk.getId(), vectors.get(i)));
            }
        }
        if (vectors == null) {
            // 本次未向量化时清理历史向量，避免重建后仍召回旧片段
            vectorIndexClient.deleteDoc(docId);
        } else {
            vectorIndexClient.replaceDoc(docId, doc.getLibId(), points);
        }
        doc.setStatus(BizKbDoc.STATUS_INDEXED);
        doc.setChunkCount(slices.size());
        doc.setSliceSource(hasText ? SOURCE_TEXT : SOURCE_TEMPLATE);
        doc.setIndexMethod(vectors == null ? METHOD_KEYWORD : METHOD_VECTOR);
        doc.setChunkSize(strategy.chunkSize());
        doc.setChunkOverlap(strategy.overlap());
        doc.setFailReason(null);
        doc.setIndexTime(LocalDateTime.now());
        docMapper.updateById(doc);

        BizKbLib lib = libMapper.selectById(doc.getLibId());
        if (lib != null) {
            int total = lib.getChunkCount() == null ? 0 : lib.getChunkCount();
            lib.setChunkCount(Math.max(0, total - oldChunks + slices.size()));
            lib.setUpdateTime(LocalDateTime.now());
            libMapper.updateById(lib);
        }
        // 片段内容已变化，失效该库与跨库检索缓存，避免继续返回旧片段
        searchCacheService.invalidate(doc.getLibId());
        return doc;
    }

    @Override
    public SliceStrategyVO sliceStrategy() {
        return sliceStrategyService.describe();
    }

    @Override
    public SlicePreviewVO preview(SlicePreviewRequest request) {
        if (request == null) {
            throw new BizException("请提供预览内容");
        }
        String content;
        String source;
        String docName = null;
        if (request.getDocId() != null) {
            BizKbDoc doc = docMapper.selectById(request.getDocId());
            if (doc == null) {
                throw new BizException("知识库文档不存在");
            }
            if (doc.getContentText() == null || doc.getContentText().isBlank()) {
                throw new BizException("该文档暂无正文，无法切片预览（PDF / Word 需解析回填正文）");
            }
            content = doc.getContentText();
            docName = doc.getDocName();
            source = "DOC";
        } else if (request.getContent() != null && !request.getContent().isBlank()) {
            content = request.getContent();
            source = "TEXT";
        } else {
            throw new BizException("请选择有正文的文档或粘贴正文后预览");
        }
        SliceStrategy strategy = sliceStrategyService.normalize(request.getChunkSize(), request.getOverlap(),
                request.getSectionMax(), request.getTableMax(), request.getHeadingDetect());
        List<ChunkSlice> slices = chunkSplitter.split(content, strategy);

        SlicePreviewVO vo = new SlicePreviewVO();
        vo.setSource(source);
        vo.setDocName(docName);
        vo.setChunkSize(strategy.chunkSize());
        vo.setOverlap(strategy.overlap());
        vo.setSectionMax(strategy.sectionMax());
        vo.setTableMax(strategy.tableMax());
        vo.setHeadingDetect(strategy.headingDetect());
        vo.setTotal(slices.size());
        int textCount = 0;
        int tableCount = 0;
        int totalChars = 0;
        int minChars = Integer.MAX_VALUE;
        int maxChars = 0;
        Set<String> sections = new LinkedHashSet<>();
        for (ChunkSlice slice : slices) {
            int length = slice.content().length();
            totalChars += length;
            minChars = Math.min(minChars, length);
            maxChars = Math.max(maxChars, length);
            if (ChunkSplitter.TYPE_TABLE.equals(slice.type())) {
                tableCount++;
            } else {
                textCount++;
            }
            if (slice.section() != null && !slice.section().isBlank()) {
                sections.add(slice.section());
            }
        }
        vo.setTextCount(textCount);
        vo.setTableCount(tableCount);
        vo.setSectionCount(sections.size());
        vo.setMinChars(slices.isEmpty() ? 0 : minChars);
        vo.setMaxChars(maxChars);
        vo.setAvgChars(slices.isEmpty() ? 0 : totalChars / slices.size());

        int limit = Math.min(slices.size(), PREVIEW_LIMIT);
        List<SlicePreviewItemVO> items = new ArrayList<>();
        for (int i = 0; i < limit; i++) {
            ChunkSlice slice = slices.get(i);
            SlicePreviewItemVO item = new SlicePreviewItemVO();
            item.setChunkNo(i + 1);
            item.setPageNo(slice.pageNo());
            item.setSection(slice.section());
            item.setType(slice.type());
            item.setTypeName(ChunkSplitter.TYPE_TABLE.equals(slice.type()) ? "表格" : "正文");
            item.setCharCount(slice.content().length());
            boolean truncated = slice.content().length() > PREVIEW_CONTENT_CHARS;
            item.setContent(truncated ? slice.content().substring(0, PREVIEW_CONTENT_CHARS) : slice.content());
            item.setTruncated(truncated);
            items.add(item);
        }
        vo.setItems(items);
        vo.setTruncated(slices.size() > limit);
        vo.setNotice("试算参数仅用于预览，未写入数据库；正式生效请先在系统参数页调整参数，"
                + "再对文档执行入库或按知识库批量重建。");
        return vo;
    }

    @Override
    public KbReindexVO reindexLib(Long libId) {
        BizKbLib lib = libMapper.selectById(libId);
        if (lib == null) {
            throw new BizException("知识库不存在");
        }
        visibilityService.requireVisible(lib);
        List<BizKbDoc> docs = docMapper.selectList(new LambdaQueryWrapper<BizKbDoc>()
                .eq(BizKbDoc::getLibId, libId)
                .orderByAsc(BizKbDoc::getId));
        long started = System.currentTimeMillis();
        int success = 0;
        int failed = 0;
        int skipped = 0;
        int chunkCount = 0;
        List<String> failedDocs = new ArrayList<>();
        for (BizKbDoc doc : docs) {
            boolean hasContent = doc.getContentText() != null && !doc.getContentText().isBlank();
            if (!hasContent && !BizKbDoc.STATUS_INDEXED.equals(doc.getStatus())) {
                skipped++;
                continue;
            }
            try {
                BizKbDoc indexed = transactionTemplate.execute(status -> index(doc.getId()));
                success++;
                chunkCount += indexed == null || indexed.getChunkCount() == null ? 0 : indexed.getChunkCount();
            } catch (RuntimeException e) {
                failed++;
                failedDocs.add(doc.getDocName());
                log.warn("知识库文档 {}（{}）重建索引失败：{}", doc.getId(), doc.getDocName(), e.getMessage());
            }
        }
        KbReindexVO vo = new KbReindexVO();
        vo.setLibId(lib.getId());
        vo.setLibName(lib.getName());
        vo.setTotal(docs.size());
        vo.setSuccess(success);
        vo.setFailed(failed);
        vo.setSkipped(skipped);
        vo.setChunkCount(chunkCount);
        vo.setElapsedMs(System.currentTimeMillis() - started);
        vo.setFailedDocs(failedDocs);
        return vo;
    }

    @Transactional
    @Override
    public BizKbDoc saveContent(Long docId, String content) {
        BizKbDoc doc = docMapper.selectById(docId);
        if (doc == null) {
            throw new BizException("知识库文档不存在");
        }
        visibilityService.requireVisible(libMapper.selectById(doc.getLibId()));
        if (content == null || content.isBlank()) {
            throw new BizException("请提供文档正文内容");
        }
        String text = content.length() > MAX_CONTENT_CHARS ? content.substring(0, MAX_CONTENT_CHARS) : content;
        doc.setContentText(text);
        docMapper.updateById(doc);
        return doc;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @Override
    public BizKbDoc backfillFromParse(String fileName, Integer pageCount, String content, Long projectId) {
        if (fileName == null || fileName.isBlank()) {
            throw new BizException("解析结果缺少文件名称，无法回填知识库");
        }
        if (content == null || content.isBlank()) {
            throw new BizException("解析结果未包含正文，跳过知识库回填");
        }
        String name = fileName.trim();
        String text = content.length() > MAX_CONTENT_CHARS ? content.substring(0, MAX_CONTENT_CHARS) : content;
        BizKbLib lib = backfillLib(projectId);
        BizKbDoc doc = docMapper.selectOne(new LambdaQueryWrapper<BizKbDoc>()
                .eq(BizKbDoc::getLibId, lib.getId())
                .eq(BizKbDoc::getDocName, name)
                .eq(BizKbDoc::getSourceType, SOURCE_PARSE)
                .last("limit 1"));
        LocalDateTime now = LocalDateTime.now();
        if (doc == null) {
            doc = new BizKbDoc();
            doc.setLibId(lib.getId());
            doc.setDocName(name);
            doc.setFileType(fileType(name));
            doc.setPageCount(pageCount == null ? 0 : pageCount);
            doc.setChunkCount(0);
            doc.setContentText(text);
            doc.setStatus(BizKbDoc.STATUS_PENDING);
            doc.setSourceType(SOURCE_PARSE);
            doc.setUploader(PARSE_UPLOADER);
            doc.setCreateTime(now);
            docMapper.insert(doc);
            lib.setFileCount((lib.getFileCount() == null ? 0 : lib.getFileCount()) + 1);
            lib.setUpdateTime(now);
            libMapper.updateById(lib);
        } else {
            doc.setContentText(text);
            if (pageCount != null) {
                doc.setPageCount(pageCount);
            }
            docMapper.updateById(doc);
        }
        return index(doc.getId());
    }

    /** 回填目标库：有项目级知识库时落项目库，否则回落全局「项目知识库」 */
    private BizKbLib backfillLib(Long projectId) {
        BizKbLib projectLib = projectLib(projectId);
        return projectLib == null ? projectRootLib() : projectLib;
    }

    /**
     * 定位当前租户的「项目知识库」根分组；历史租户缺失时按默认种子口径补建。
     * 查询经过租户插件过滤，不会跨租户取到同名库。
     */
    private BizKbLib projectRootLib() {
        BizKbLib root = libMapper.selectOne(new LambdaQueryWrapper<BizKbLib>()
                .eq(BizKbLib::getName, PARSE_LIB_NAME)
                .eq(BizKbLib::getParentId, 0L)
                .orderByAsc(BizKbLib::getId)
                .last("LIMIT 1"));
        if (root != null) {
            return root;
        }
        BizKbLib lib = new BizKbLib();
        lib.setName(PARSE_LIB_NAME);
        lib.setParentId(0L);
        lib.setType("项目");
        lib.setScope(KbVisibilityService.SCOPE_GLOBAL);
        lib.setDescription("项目申报材料解析后的结构化片段与各项目知识库分组");
        lib.setStatus("ENABLED");
        lib.setFileCount(0);
        lib.setChunkCount(0);
        lib.setCreateTime(LocalDateTime.now());
        lib.setUpdateTime(LocalDateTime.now());
        libMapper.insert(lib);
        return lib;
    }

    @Transactional
    @Override
    public void deleteDoc(Long docId) {
        BizKbDoc doc = docMapper.selectById(docId);
        if (doc == null) {
            throw new BizException("知识库文档不存在");
        }
        visibilityService.requireVisible(libMapper.selectById(doc.getLibId()));
        chunkMapper.delete(new LambdaQueryWrapper<BizKbChunk>().eq(BizKbChunk::getDocId, docId));
        docMapper.deleteById(docId);
        vectorIndexClient.deleteDoc(docId);
        BizKbLib lib = libMapper.selectById(doc.getLibId());
        if (lib != null) {
            lib.setFileCount(Math.max(0, (lib.getFileCount() == null ? 0 : lib.getFileCount()) - 1));
            lib.setChunkCount(Math.max(0, (lib.getChunkCount() == null ? 0 : lib.getChunkCount())
                    - (doc.getChunkCount() == null ? 0 : doc.getChunkCount())));
            lib.setUpdateTime(LocalDateTime.now());
            libMapper.updateById(lib);
        }
        searchCacheService.invalidate(doc.getLibId());
    }

    @Override
    public List<KbSearchResultVO> search(String query, Long libId, Integer topK) {
        String trimmed = requireQuery(query);
        if (libId != null) {
            visibilityService.requireVisible(libMapper.selectById(libId));
        }
        return executeSearch(trimmed, libId, topK);
    }

    @Override
    public ProjectSearchResult searchProject(String query, Long projectId, Integer topK) {
        String trimmed = requireQuery(query);
        if (projectId == null) {
            return new ProjectSearchResult(null, List.of());
        }
        BizKbLib lib = projectLib(projectId);
        if (lib == null) {
            return new ProjectSearchResult(null, List.of());
        }
        // 后台调度/任务执行线程可能没有登录态；项目边界已由任务与 projectId 确定。
        // 存在登录态时仍按项目成员/管理员权限校验，避免用户借工作流节点越权检索。
        if (visibilityService.currentUserId() != null) {
            visibilityService.requireVisible(lib);
        }
        return new ProjectSearchResult(lib, executeSearch(trimmed, lib.getId(), topK));
    }

    private String requireQuery(String query) {
        if (query == null || query.isBlank()) {
            throw new BizException("请输入检索内容");
        }
        return query.trim();
    }

    private List<KbSearchResultVO> executeSearch(String trimmed, Long libId, Integer topK) {
        int limit = Math.min(Math.max(topK == null ? 5 : topK, 1), 20);
        String embedModel = embeddingClient.isConfigured() ? embeddingClient.model() : null;
        if (!searchCacheService.enabled()) {
            return searchInternal(trimmed, libId, limit, queryVector(trimmed));
        }
        String key = searchCacheService.key(trimmed, libId, limit, embedModel, cacheScope(libId));
        KbSearchCacheService.CachedSearch cached = searchCacheService.get(key);
        if (cached != null) {
            return cached.results();
        }
        List<Double> vector = queryVector(trimmed);
        List<KbSearchResultVO> results = searchInternal(trimmed, libId, limit, vector);
        searchCacheService.put(key, trimmed, libId, limit,
                vector == null ? METHOD_KEYWORD : METHOD_HYBRID, embedModel, results);
        return results;
    }

    @Override
    public KbSearchBatchVO searchBatch(KbSearchBatchRequest request) {
        List<String> rawQueries = new ArrayList<>();
        if (request != null && request.getQueries() != null) {
            for (String item : request.getQueries()) {
                if (item != null && !item.isBlank()) {
                    rawQueries.add(item.trim());
                }
            }
        }
        if (rawQueries.isEmpty()) {
            throw new BizException("请输入检索内容");
        }
        if (rawQueries.size() > MAX_BATCH_QUERIES) {
            throw new BizException("单次批量检索最多 " + MAX_BATCH_QUERIES + " 条");
        }
        long started = System.currentTimeMillis();
        int limit = Math.min(Math.max(request.getTopK() == null ? 5 : request.getTopK(), 1), 20);
        Long libId = request.getLibId();
        if (libId != null) {
            visibilityService.requireVisible(libMapper.selectById(libId));
        }
        String embedModel = embeddingClient.isConfigured() ? embeddingClient.model() : null;
        boolean cacheEnabled = searchCacheService.enabled();
        String scopeKey = cacheScope(libId);

        Map<String, BatchSlot> unique = new LinkedHashMap<>();
        for (String query : rawQueries) {
            unique.computeIfAbsent(KbSearchCacheService.normalizeQuery(query), key -> new BatchSlot(query));
        }
        List<BatchSlot> missSlots = new ArrayList<>();
        for (BatchSlot slot : unique.values()) {
            if (cacheEnabled) {
                slot.cacheKey = searchCacheService.key(slot.query, libId, limit, embedModel, scopeKey);
                KbSearchCacheService.CachedSearch cached = searchCacheService.get(slot.cacheKey);
                if (cached != null) {
                    slot.results = cached.results();
                    slot.source = cached.source();
                    slot.cacheHit = true;
                    continue;
                }
            }
            missSlots.add(slot);
        }
        if (!missSlots.isEmpty()) {
            List<List<Double>> vectors = embedModel == null ? null
                    : embedQueries(missSlots.stream().map(slot -> slot.query).toList());
            for (int i = 0; i < missSlots.size(); i++) {
                BatchSlot slot = missSlots.get(i);
                List<Double> vector = vectors != null && i < vectors.size() ? vectors.get(i) : null;
                slot.results = searchInternal(slot.query, libId, limit, vector);
                slot.source = SOURCE_COMPUTED;
                if (cacheEnabled) {
                    searchCacheService.put(slot.cacheKey, slot.query, libId, limit,
                            vector == null ? METHOD_KEYWORD : METHOD_HYBRID, embedModel, slot.results);
                }
            }
        }

        KbSearchBatchVO vo = new KbSearchBatchVO();
        vo.setTotal(rawQueries.size());
        vo.setUnique(unique.size());
        vo.setCacheHits((int) unique.values().stream().filter(slot -> slot.cacheHit).count());
        vo.setComputed(missSlots.size());
        Set<String> seen = new HashSet<>();
        List<KbSearchBatchItemVO> items = new ArrayList<>();
        for (String query : rawQueries) {
            String normalized = KbSearchCacheService.normalizeQuery(query);
            BatchSlot slot = unique.get(normalized);
            boolean first = seen.add(normalized);
            KbSearchBatchItemVO item = new KbSearchBatchItemVO();
            item.setQuery(query);
            item.setReused(!first);
            item.setCacheHit(first && slot.cacheHit);
            item.setSource(first ? slot.source : SOURCE_REUSED);
            item.setResults(slot.results);
            items.add(item);
        }
        vo.setItems(items);
        vo.setElapsedMs(System.currentTimeMillis() - started);
        return vo;
    }

    @Override
    public KbSearchCacheStatsVO cacheStats() {
        return searchCacheService.stats();
    }

    @Override
    public int clearCache() {
        return searchCacheService.clear();
    }

    /** 检索缓存作用域：指定库时按库隔离，全库检索时按当前用户可见库集合隔离，避免跨用户读到他人结果 */
    private String cacheScope(Long libId) {
        return libId == null ? visibilityService.cacheScopeKey() : "LIB:" + libId;
    }

    private List<KbSearchResultVO> searchInternal(String query, Long libId, int limit, List<Double> queryVector) {
        // 停用的知识库不参与检索：全库检索时剔除，指定库检索到停用库时直接返回空
        List<Long> enabledLibIds = libMapper.selectList(new LambdaQueryWrapper<BizKbLib>()
                        .eq(BizKbLib::getStatus, "ENABLED"))
                .stream().map(BizKbLib::getId).toList();
        List<Long> scope;
        if (libId != null) {
            if (!enabledLibIds.contains(libId)) {
                return List.of();
            }
            scope = List.of(libId);
        } else {
            List<Long> visible = visibilityService.visibleLibIdsOrNull();
            scope = visible == null ? enabledLibIds
                    : visible.stream().filter(enabledLibIds::contains).toList();
        }
        if (scope.isEmpty()) {
            return List.of();
        }
        // 已接入向量检索库时优先 ANN 召回；未配置、调用异常或召回为空时回落库表余弦
        if (queryVector != null && vectorIndexClient.isConfigured()) {
            List<VectorIndexClient.Hit> hits = vectorIndexClient.search(scope, queryVector,
                    Math.max(limit * VECTOR_RECALL_FACTOR, limit));
            if (hits != null && !hits.isEmpty()) {
                return searchByHits(query, scope, limit, hits);
            }
        }
        List<BizKbChunk> candidates = chunkMapper.selectList(new LambdaQueryWrapper<BizKbChunk>()
                .in(scope != null, BizKbChunk::getLibId, scope)
                .orderByAsc(BizKbChunk::getId)
                .last("limit " + CANDIDATE_LIMIT));
        if (candidates.isEmpty()) {
            return List.of();
        }
        Map<Long, BizKbDoc> docMap = docsOf(candidates);
        Map<Long, BizKbLib> libMap = libsById();

        List<KbSearchResultVO> results = new ArrayList<>();
        for (BizKbChunk chunk : candidates) {
            BizKbDoc doc = docMap.get(chunk.getDocId());
            Double vectorScore = queryVector == null ? null
                    : EmbeddingClient.cosine(queryVector, parseVector(chunk.getEmbedding()));
            KbSearchResultVO vo = buildResult(chunk, doc,
                    doc == null ? null : libMap.get(doc.getLibId()), query, vectorScore);
            if (vo != null) {
                results.add(vo);
            }
        }
        return top(results, limit);
    }

    /** 向量库召回结果回表：按片段 ID 取正文，融合关键词分并按库范围剔除越权片段 */
    private List<KbSearchResultVO> searchByHits(String query, List<Long> scope, int limit,
                                                List<VectorIndexClient.Hit> hits) {
        Map<Long, Double> scores = new LinkedHashMap<>();
        for (VectorIndexClient.Hit hit : hits) {
            scores.putIfAbsent(hit.chunkId(), hit.score());
        }
        List<BizKbChunk> chunks = chunkMapper.selectBatchIds(scores.keySet());
        if (chunks == null || chunks.isEmpty()) {
            return List.of();
        }
        Set<Long> allowed = new HashSet<>(scope);
        List<BizKbChunk> scoped = chunks.stream()
                .filter(chunk -> allowed.contains(chunk.getLibId()))
                .toList();
        if (scoped.isEmpty()) {
            return List.of();
        }
        Map<Long, BizKbDoc> docMap = docsOf(scoped);
        Map<Long, BizKbLib> libMap = libsById();
        List<KbSearchResultVO> results = new ArrayList<>();
        for (BizKbChunk chunk : scoped) {
            BizKbDoc doc = docMap.get(chunk.getDocId());
            KbSearchResultVO vo = buildResult(chunk, doc,
                    doc == null ? null : libMap.get(doc.getLibId()), query,
                    scores.getOrDefault(chunk.getId(), 0.0));
            if (vo != null) {
                results.add(vo);
            }
        }
        return top(results, limit);
    }

    /** 单条命中构造：有向量分时按「向量 0.7 + 关键词 0.3」融合，无向量分标注 KEYWORD */
    private KbSearchResultVO buildResult(BizKbChunk chunk, BizKbDoc doc, BizKbLib lib,
                                         String query, Double vectorScore) {
        String docName = doc == null ? "" : doc.getDocName();
        double keywordScore = keywordScore(chunk.getContent(), docName, query);
        double score = vectorScore == null ? keywordScore
                : WEIGHT_VECTOR * vectorScore + WEIGHT_KEYWORD * keywordScore;
        if (score <= 0) {
            return null;
        }
        KbSearchResultVO vo = new KbSearchResultVO();
        vo.setDocId(chunk.getDocId());
        vo.setDocName(doc == null ? "—" : docName);
        vo.setLibName(lib == null ? "—" : lib.getName());
        vo.setPageNo(chunk.getPageNo());
        vo.setSection(chunk.getSection());
        vo.setContent(chunk.getContent());
        vo.setScore(round(score));
        vo.setVectorScore(vectorScore == null ? null : round(vectorScore));
        vo.setKeywordScore(round(keywordScore));
        vo.setMethod(vectorScore == null ? METHOD_KEYWORD : METHOD_HYBRID);
        return vo;
    }

    private List<KbSearchResultVO> top(List<KbSearchResultVO> results, int limit) {
        return results.stream()
                .sorted(Comparator.comparingDouble(KbSearchResultVO::getScore).reversed())
                .limit(limit)
                .collect(Collectors.toList());
    }

    private Map<Long, BizKbDoc> docsOf(List<BizKbChunk> chunks) {
        return docMapper.selectBatchIds(
                        chunks.stream().map(BizKbChunk::getDocId).distinct().toList())
                .stream().collect(Collectors.toMap(BizKbDoc::getId, Function.identity()));
    }

    private Map<Long, BizKbLib> libsById() {
        return libMapper.selectList(new LambdaQueryWrapper<BizKbLib>())
                .stream().collect(Collectors.toMap(BizKbLib::getId, Function.identity()));
    }

    /** 批量查询向量化：一次调用返回与入参顺序一致的向量，失败返回 null 由调用方降级关键词。 */
    private List<List<Double>> embedQueries(List<String> texts) {
        if (!embeddingClient.isConfigured()) {
            return null;
        }
        try {
            List<List<Double>> vectors = embeddingClient.embed(texts);
            return vectors.size() == texts.size() ? vectors : null;
        } catch (RuntimeException e) {
            log.warn("批量检索查询向量化失败，降级关键词检索：{}", e.getMessage());
            return null;
        }
    }

    /** 批量检索中间态：按规范化查询去重后的单条槽位。 */
    private static final class BatchSlot {
        private final String query;
        private String cacheKey;
        private String source;
        private boolean cacheHit;
        private List<KbSearchResultVO> results;

        private BatchSlot(String query) {
            this.query = query;
        }
    }

    // ------------------------------------------------------------------
    // 切片：真实正文交由 ChunkSplitter 按当前策略切分，无正文时用模板占位并标注来源
    // ------------------------------------------------------------------

    private List<ChunkSlice> templateSlices(String title) {
        return List.of(
                new ChunkSlice(1, "一、总则与适用范围",
                        "《" + title + "》明确了适用范围与基本原则，相关项目应当结合实际严格执行。",
                        ChunkSplitter.TYPE_TEXT),
                new ChunkSlice(2, "二、核心要求与口径",
                        "《" + title + "》对关键口径提出要求：数据来源应当可核验，测算过程应当完整留痕。",
                        ChunkSplitter.TYPE_TEXT),
                new ChunkSlice(3, "三、执行与监督",
                        "《" + title + "》规定主管部门应当加强监督检查，发现问题的应当及时整改并报告。",
                        ChunkSplitter.TYPE_TEXT));
    }

    /** 文本类文件直接读取正文入库；其他类型（PDF/DOCX 等）留空，待解析服务回填 */
    private String readTextContent(MultipartFile file) {
        String name = file.getOriginalFilename();
        if (name == null || !name.toLowerCase().matches(".*\\.(txt|md|markdown|csv|json|log)$")) {
            return null;
        }
        if (file.getSize() > MAX_CONTENT_CHARS) {
            log.warn("知识库文件 {} 超过正文入库上限，跳过正文读取", name);
            return null;
        }
        try {
            String text = new String(file.getBytes(), StandardCharsets.UTF_8);
            return text.length() > MAX_CONTENT_CHARS ? text.substring(0, MAX_CONTENT_CHARS) : text;
        } catch (Exception e) {
            log.warn("知识库文件 {} 正文读取失败，仅保留元数据：{}", name, e.getMessage());
            return null;
        }
    }

    // ------------------------------------------------------------------
    // 向量化与打分
    // ------------------------------------------------------------------

    /** 批量向量化；未配置或调用异常返回 null，由调用方降级为关键词索引 */
    private List<List<Double>> embedAll(List<String> texts, Long docId) {
        if (!embeddingClient.isConfigured()) {
            return null;
        }
        try {
            List<List<Double>> vectors = embeddingClient.embed(texts);
            return vectors.size() == texts.size() ? vectors : null;
        } catch (RuntimeException e) {
            log.warn("知识库文档 {} 向量化失败，降级关键词索引：{}", docId, e.getMessage());
            return null;
        }
    }

    /** 查询向量；未配置或调用异常返回 null，检索降级纯关键词 */
    private List<Double> queryVector(String query) {
        if (!embeddingClient.isConfigured()) {
            return null;
        }
        try {
            List<List<Double>> vectors = embeddingClient.embed(List.of(query));
            return vectors.isEmpty() ? null : vectors.get(0);
        } catch (RuntimeException e) {
            log.warn("检索查询向量化失败，降级关键词检索：{}", e.getMessage());
            return null;
        }
    }

    /**
     * 关键词打分（0~1，可解释）：完整命中记 1；否则按查询 2-gram 在片段中的覆盖率折算；
     * 文档名完整命中时不低于 0.85。
     */
    private double keywordScore(String content, String docName, String query) {
        String text = content == null ? "" : content;
        String q = query.trim();
        double score = 0;
        if (text.contains(q)) {
            score = 1.0;
        } else {
            int total = 0;
            int hits = 0;
            for (int i = 0; i + 2 <= q.length(); i++) {
                total++;
                if (text.contains(q.substring(i, i + 2))) {
                    hits++;
                }
            }
            if (total > 0 && hits > 0) {
                score = 0.35 + 0.65 * (double) hits / total;
            }
        }
        if (docName != null && !docName.isBlank() && docName.contains(q)) {
            score = Math.max(score, 0.85);
        }
        return score;
    }

    private List<Double> parseVector(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            List<Double> vector = objectMapper.readValue(json, objectMapper.getTypeFactory()
                    .constructCollectionType(List.class, Double.class));
            return vector.isEmpty() ? null : vector;
        } catch (Exception e) {
            log.debug("片段向量解析失败，按无向量处理：{}", e.getMessage());
            return null;
        }
    }

    private String toJson(List<Double> vector) {
        try {
            return objectMapper.writeValueAsString(vector);
        } catch (Exception e) {
            throw new IllegalStateException("片段向量序列化失败", e);
        }
    }

    private Double round(double value) {
        return Math.round(Math.max(0, Math.min(1, value)) * 10000) / 10000.0;
    }

    private String fileType(String fileName) {
        if (fileName == null) {
            return "PDF";
        }
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".docx") || lower.endsWith(".doc")) {
            return "DOCX";
        }
        if (lower.endsWith(".xlsx") || lower.endsWith(".xls")) {
            return "XLSX";
        }
        return "PDF";
    }

    private String sizeText(long bytes) {
        if (bytes >= 1024 * 1024) {
            return String.format("%.1f MB", bytes / 1024.0 / 1024.0);
        }
        return Math.max(1, bytes / 1024) + " KB";
    }
}
