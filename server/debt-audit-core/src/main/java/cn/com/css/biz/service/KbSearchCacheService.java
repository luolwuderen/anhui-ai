package cn.com.css.biz.service;

import cn.com.css.biz.dto.KbSearchCacheStatsVO;
import cn.com.css.biz.dto.KbSearchResultVO;

import java.util.List;
import java.util.Locale;

/**
 * 知识库检索结果缓存（T11-05）：L1 进程内 TTL 缓存 + L2 数据库持久缓存。
 * <p>
 * 参数落 sys_param（category=AI，见 V59 迁移），缺失或非法回落默认并告警，越界夹取；
 * 缓存键由「知识库 | TopK | 向量模型 | 规范化查询」摘要生成，索引或文档变更时按库失效；
 * 缓存读写在异常时按未命中处理并告警，不阻断检索主流程，也不伪造结果。
 */
public interface KbSearchCacheService {

    public static final String KEY_ENABLED = "ai.cache.search_enabled";

    public static final String KEY_L1_TTL = "ai.cache.l1_ttl_seconds";

    public static final String KEY_L2_TTL = "ai.cache.l2_ttl_seconds";

    public static final String KEY_MAX_ENTRIES = "ai.cache.max_entries";

    public static final boolean DEFAULT_ENABLED = true;

    public static final int DEFAULT_L1_TTL_SECONDS = 60;

    public static final int DEFAULT_L2_TTL_SECONDS = 600;

    public static final int DEFAULT_MAX_ENTRIES = 500;

    public static final int L1_TTL_MIN = 5;

    public static final int L1_TTL_MAX = 600;

    public static final int L2_TTL_MIN = 30;

    public static final int L2_TTL_MAX = 86_400;

    public static final int MAX_ENTRIES_MIN = 50;

    public static final int MAX_ENTRIES_MAX = 5_000;

    /** 当前生效缓存参数。 */
    public record Config(boolean enabled, int l1TtlSeconds, int l2TtlSeconds, int maxEntries) {
    }

    /** 缓存命中结果：source 为 L1 或 L2。 */
    public record CachedSearch(List<KbSearchResultVO> results, String source) {
    }

    /** 缓存开关：每次检索前读取，参数页修改后即时生效。 */
    boolean enabled();

    /** 缓存键：SHA-256(知识库 | TopK | 向量模型 | 规范化查询)，避免明文查询作为键。 */
    String key(String query, Long libId, int topK, String embedModel);

    /**
     * 带数据权限作用域的缓存键：不同用户可见库集合不同则键不同，
     * 防止全库检索时复用其他用户的缓存结果造成越权。
     */
    String key(String query, Long libId, int topK, String embedModel, String scopeKey);

    /** 读取缓存：L1 命中直接返回；L2 命中回填 L1 并累加命中次数。 */
    CachedSearch get(String key);

    /** 写入缓存：先写 L1，再写 L2；序列化或持久化异常不阻断检索。 */
    void put(String key, String query, Long libId, int topK, String method, String embedModel,
        List<KbSearchResultVO> results);

    /**
     * 索引/文档变更后失效缓存：同时清理该知识库与跨库（lib_id 为空）缓存；
     * 传 null 表示清空全部。
     */
    void invalidate(Long libId);

    /** 清空两级缓存，返回删除的 L2 行数。 */
    int clear();

    /** 缓存看板：参数、规模、命中统计与最近条目。 */
    KbSearchCacheStatsVO stats();

    /** 规范化检索词：去首尾空白、压缩连续空白、统一小写，保证等价查询复用同一缓存。 */
    static String normalizeQuery(String query) {
        if (query == null) {
            return "";
        }
        return query.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
