package cn.com.css.biz.service;

import cn.com.css.biz.dto.KbCreateLibRequest;
import cn.com.css.biz.dto.KbReindexVO;
import cn.com.css.biz.dto.KbSearchBatchRequest;
import cn.com.css.biz.dto.KbSearchBatchVO;
import cn.com.css.biz.dto.KbSearchCacheStatsVO;
import cn.com.css.biz.dto.KbSearchResultVO;
import cn.com.css.biz.dto.KbSliceStrategyRequest;
import cn.com.css.biz.dto.KbUpdateLibRequest;
import cn.com.css.biz.dto.SlicePreviewRequest;
import cn.com.css.biz.dto.SlicePreviewVO;
import cn.com.css.biz.dto.SliceStrategyVO;
import cn.com.css.biz.entity.BizKbDoc;
import cn.com.css.biz.entity.BizKbLib;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 知识库：库/文档管理、切片索引与混合检索（T04-12 / T04-13）。
 * 接入 bge-small-zh 向量服务后，重建索引同步写入片段向量，检索按「向量相似度 0.7 + 关键词命中 0.3」融合排序；
 * 未接入或向量化失败时回落纯关键词打分，并在结果 method 中标注，不伪造相似度分数。
 */
public interface KbService {

    /** 检索方式标注 */
    public static final String METHOD_HYBRID = "HYBRID";

    public static final String METHOD_VECTOR = "VECTOR";

    public static final String METHOD_KEYWORD = "KEYWORD";

    /** 切片来源标注 */
    public static final String SOURCE_TEXT = "TEXT";

    public static final String SOURCE_TEMPLATE = "TEMPLATE";

    /** 文档来源标注：解析产物回填 */
    public static final String SOURCE_PARSE = "PARSE";

    /** 解析产物回填的目标知识库与操作人标注 */
    public static final String PARSE_LIB_NAME = "项目知识库";

    /** 批量检索结果来源标注 */
    public static final String SOURCE_CACHE_L1 = "L1";

    public static final String SOURCE_CACHE_L2 = "L2";

    public static final String SOURCE_COMPUTED = "COMPUTED";

    public static final String SOURCE_REUSED = "REUSED";

    /** 项目知识库准备结果：lib 为库实体，created 表示本次是否新建。 */
    public record ProjectLibResult(BizKbLib lib, boolean created) {
    }

    /** 项目库检索结果：lib 为空表示项目未绑定启用的项目库，results 为库内命中片段。 */
    public record ProjectSearchResult(BizKbLib lib, List<KbSearchResultVO> results) {
    }

    List<BizKbLib> libs();

    /**
     * 当前用户可见的项目级知识库：无项目库或无权访问时返回 null，由调用方决定是否回落全库。
     */
    BizKbLib visibleProjectLib(Long projectId);

    /**
     * 为项目准备项目级知识库（工作流节点使用，不做登录态可见性校验）：
     * 已有启用的项目库直接复用；没有则按项目名创建，名称冲突时追加项目标识。
     */
    ProjectLibResult ensureProjectLib(Long projectId, String preferredName);

    List<BizKbDoc> docs(Long libId, String keyword, String status);

    BizKbLib createLib(KbCreateLibRequest request);

    /** 区划归一：去空、去重、逗号拼接，最长 200 字符 */    /** 修改知识库级切片策略：空策略表示沿用全局，CUSTOM 需携带参数 */
    BizKbLib updateSliceStrategy(Long libId, KbSliceStrategyRequest request);

    /** 编辑知识库基础信息：名称/类型/说明/区划/上级与切片策略，归属范围与项目不在此处变更 */
    BizKbLib updateLib(Long libId, KbUpdateLibRequest request);

    /** 启停知识库：停用后不再参与检索，已生成的片段与索引保留 */
    BizKbLib updateStatus(Long libId, String status);

    BizKbDoc upload(Long libId, MultipartFile file, String uploader);

    /**
     * 重建索引：清理旧片段，按当前切片策略（章节标题 + 表格块 + 重叠）切分并写入片段表；
     * 已接入向量服务时同步生成片段向量（T04-12），否则仅关键词索引并在 index_method 标注 KEYWORD；
     * 已接入向量检索库时把片段向量同步写入向量库，写入失败仅记录并回落库表余弦，不影响索引本身。
     */
    BizKbDoc index(Long docId);

    /** 当前生效切片策略（含默认值、取值范围与参数键），供知识库页展示。 */
    SliceStrategyVO sliceStrategy();

    /**
     * 切片试算：按文档正文或粘贴正文预览片段，参数为空取当前生效值；
     * 提交的参数仅本次预览使用，不落库、不触发重建。
     */
    SlicePreviewVO preview(SlicePreviewRequest request);

    /**
     * 按知识库批量重建切片（回溯重建）：逐文档独立事务执行，失败不中断并回传失败文件；
     * 无正文且未入库的二进制文档跳过，不生成模板占位片段。
     */
    KbReindexVO reindexLib(Long libId);

    /**
     * 回填文档正文（供文档解析服务或运维导入使用）：写入后需再执行重建索引才会生效。
     */
    BizKbDoc saveContent(Long docId, String content);

    /**
     * 解析产物回填（ParseService → KbService）：按「目标库 + 文档名 + 来源 PARSE」定位文档，
     * 已存在则覆盖正文与页数（重复解析幂等，不产生重复文档），随后重建索引；
     * 目标库优先取项目级知识库，无项目库时回落全局「项目知识库」；
     * 独立事务执行，回填失败不影响解析任务本身。
     */
    BizKbDoc backfillFromParse(String fileName, Integer pageCount, String content, Long projectId);

    void deleteDoc(Long docId);

    /**
     * 混合检索（T04-13）：向量相似度 0.7 + 关键词命中 0.3 融合排序，返回文件 / 页码 / 章节 / 片段。
     * 未接入向量服务或查询向量化失败时回落纯关键词打分；均不伪造相似度分数。
     * T11-05：结果进入 L1 进程内 + L2 数据库两级缓存，相同条件直接复用，索引变更自动失效。
     */
    List<KbSearchResultVO> search(String query, Long libId, Integer topK);

    /**
     * 按项目检索其启用的项目级知识库，供工作流/任务执行链路做项目材料隔离。
     * 有登录态时仍执行项目库可见性校验；无登录态的调度/异步执行按已授权任务的 projectId 限定库范围。
     * 项目未绑定项目库时返回 {@code lib=null} 与空结果，不自动扩大到全局库。
     */
    ProjectSearchResult searchProject(String query, Long projectId, Integer topK);

    /**
     * 批量检索（T11-05）：同批次重复查询去重复用，未命中缓存的查询合并为一次向量化调用，
     * 单条结果按 L1 / L2 / COMPUTED / REUSED 标注来源；单次最多 20 条。
     */
    KbSearchBatchVO searchBatch(KbSearchBatchRequest request);

    /** 检索缓存看板（T11-05）。 */
    KbSearchCacheStatsVO cacheStats();

    /** 清空两级检索缓存，返回删除的 L2 行数（T11-05）。 */
    int clearCache();
}
