package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.KbSearchCacheStatsVO;
import cn.com.css.biz.dto.KbSearchResultVO;
import cn.com.css.biz.entity.BizKbSearchCache;
import cn.com.css.biz.mapper.BizKbSearchCacheMapper;
import cn.com.css.biz.service.KbSearchCacheService;
import cn.com.css.common.tenant.TenantContext;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import static cn.com.css.biz.service.KbSearchCacheService.normalizeQuery;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * {@link KbSearchCacheService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class KbSearchCacheServiceImpl implements KbSearchCacheService {

    private static final Logger log = LoggerFactory.getLogger(KbSearchCacheService.class);
    private static final TypeReference<List<KbSearchResultVO>> RESULT_TYPE = new TypeReference<>() {
    };




    private static final List<String> PARAM_KEYS = List.of(KEY_ENABLED, KEY_L1_TTL, KEY_L2_TTL, KEY_MAX_ENTRIES);
    private static final int RECENT_LIMIT = 10;
    private static final int EXPIRE_CLEAN_EVERY = 50;

    private static final String SOURCE_L1 = "L1";
    private static final String SOURCE_L2 = "L2";

    private final SysParamMapper paramMapper;
    private final BizKbSearchCacheMapper cacheMapper;
    private final ObjectMapper objectMapper;

    private final Map<String, L1Entry> l1 = new ConcurrentHashMap<>();
    private final AtomicLong l1Hits = new AtomicLong();
    private final AtomicLong l2Hits = new AtomicLong();
    private final AtomicLong misses = new AtomicLong();
    private final AtomicLong stores = new AtomicLong();
    private final AtomicLong invalidations = new AtomicLong();

    @Override
    public boolean enabled() {
        return config().enabled();
    }

    @Override
    public String key(String query, Long libId, int topK, String embedModel) {
        return key(query, libId, topK, embedModel, "ALL");
    }

    @Override
    public String key(String query, Long libId, int topK, String embedModel, String scopeKey) {
        String raw = (libId == null ? 0L : libId) + "|" + topK + "|"
                + (embedModel == null || embedModel.isBlank() ? "none" : embedModel.trim())
                + "|" + (scopeKey == null || scopeKey.isBlank() ? "ALL" : scopeKey)
                + "|" + normalizeQuery(query);
        return sha256(raw);
    }


    @Override
    public CachedSearch get(String key) {
        Config cfg = config();
        if (!cfg.enabled()) {
            return null;
        }
        long nowMs = System.currentTimeMillis();
        L1Entry entry = l1.get(key);
        if (entry != null) {
            if (entry.expireAt() > nowMs) {
                l1Hits.incrementAndGet();
                return new CachedSearch(entry.results(), SOURCE_L1);
            }
            l1.remove(key, entry);
        }
        misses.incrementAndGet();
        try {
            BizKbSearchCache row = cacheMapper.selectOne(new LambdaQueryWrapper<BizKbSearchCache>()
                    .eq(BizKbSearchCache::getCacheKey, key)
                    .gt(BizKbSearchCache::getExpireTime, LocalDateTime.now())
                    .last("limit 1"));
            if (row == null) {
                return null;
            }
            List<KbSearchResultVO> results = objectMapper.readValue(row.getResultJson(), RESULT_TYPE);
            l1.put(key, new L1Entry(row.getLibId(), results, nowMs + cfg.l1TtlSeconds() * 1000L));
            trimL1(cfg.maxEntries(), nowMs);
            l2Hits.incrementAndGet();
            cacheMapper.touch(key, LocalDateTime.now());
            return new CachedSearch(results, SOURCE_L2);
        } catch (Exception e) {
            log.warn("检索缓存读取失败，按未命中处理：{}", e.getMessage());
            return null;
        }
    }

    @Override
    public void put(String key, String query, Long libId, int topK, String method, String embedModel,
                    List<KbSearchResultVO> results) {
        Config cfg = config();
        if (!cfg.enabled() || results == null) {
            return;
        }
        long nowMs = System.currentTimeMillis();
        LocalDateTime now = LocalDateTime.now();
        l1.put(key, new L1Entry(libId, results, nowMs + cfg.l1TtlSeconds() * 1000L));
        trimL1(cfg.maxEntries(), nowMs);
        long count = stores.incrementAndGet();
        try {
            String json = objectMapper.writeValueAsString(results);
            if (count % EXPIRE_CLEAN_EVERY == 0) {
                // 缓存清理需覆盖全部租户，不能只清理当前租户的过期行
                TenantContext.platform(() -> cacheMapper.deleteExpired(now));
            }
            BizKbSearchCache row = cacheMapper.selectOne(new LambdaQueryWrapper<BizKbSearchCache>()
                    .eq(BizKbSearchCache::getCacheKey, key)
                    .last("limit 1"));
            if (row == null) {
                row = new BizKbSearchCache();
                row.setCacheKey(key);
                row.setLibId(libId);
                row.setTopK(topK);
                row.setQueryText(truncate(query));
                row.setMethod(method);
                row.setEmbedModel(embedModel);
                row.setResultJson(json);
                row.setHitCount(0);
                row.setCreateTime(now);
                row.setExpireTime(now.plusSeconds(cfg.l2TtlSeconds()));
                cacheMapper.insert(row);
            } else {
                row.setLibId(libId);
                row.setTopK(topK);
                row.setQueryText(truncate(query));
                row.setMethod(method);
                row.setEmbedModel(embedModel);
                row.setResultJson(json);
                row.setExpireTime(now.plusSeconds(cfg.l2TtlSeconds()));
                cacheMapper.updateById(row);
            }
        } catch (Exception e) {
            log.warn("检索缓存写入失败，本次检索结果正常返回：{}", e.getMessage());
        }
    }

    @Override
    public void invalidate(Long libId) {
        l1.entrySet().removeIf(entry -> libId == null
                || entry.getValue().libId() == null
                || libId.equals(entry.getValue().libId()));
        try {
            LambdaQueryWrapper<BizKbSearchCache> wrapper = new LambdaQueryWrapper<>();
            if (libId != null) {
                wrapper.isNull(BizKbSearchCache::getLibId).or().eq(BizKbSearchCache::getLibId, libId);
            }
            cacheMapper.delete(wrapper);
            invalidations.incrementAndGet();
        } catch (Exception e) {
            log.warn("检索缓存失效失败，等待 TTL 自然过期：{}", e.getMessage());
        }
    }

    @Override
    public int clear() {
        l1.clear();
        invalidations.incrementAndGet();
        try {
            return cacheMapper.delete(null);
        } catch (Exception e) {
            log.warn("检索缓存清理失败：{}", e.getMessage());
            return 0;
        }
    }

    @Override
    public KbSearchCacheStatsVO stats() {
        Config cfg = config();
        long nowMs = System.currentTimeMillis();
        l1.entrySet().removeIf(entry -> entry.getValue().expireAt() <= nowMs);
        LocalDateTime now = LocalDateTime.now();

        KbSearchCacheStatsVO vo = new KbSearchCacheStatsVO();
        vo.setEnabled(cfg.enabled());
        vo.setL1TtlSeconds(cfg.l1TtlSeconds());
        vo.setL2TtlSeconds(cfg.l2TtlSeconds());
        vo.setMaxEntries(cfg.maxEntries());
        vo.setL1Entries(l1.size());
        vo.setL1Hits(l1Hits.get());
        vo.setL2Hits(l2Hits.get());
        vo.setMisses(misses.get());
        vo.setStores(stores.get());
        vo.setInvalidations(invalidations.get());
        long hits = l1Hits.get() + l2Hits.get();
        long lookups = hits + misses.get();
        vo.setHitRate(lookups == 0 ? 0 : Math.round(hits * 1000.0 / lookups) / 10.0);
        vo.setParamKeys(PARAM_KEYS);
        vo.setNotice("检索结果按「知识库 + TopK + 向量模型 + 检索词」缓存，索引重建或文档删除会自动失效；"
                + "参数在「系统管理 / 参数配置」（分类 AI 模型）中修改后即时生效。");

        List<KbSearchCacheStatsVO.RecentEntry> recent = new ArrayList<>();
        try {
            vo.setL2Entries(cacheMapper.selectCount(new LambdaQueryWrapper<BizKbSearchCache>()
                    .gt(BizKbSearchCache::getExpireTime, now)));
            List<BizKbSearchCache> rows = cacheMapper.selectList(new LambdaQueryWrapper<BizKbSearchCache>()
                    .orderByDesc(BizKbSearchCache::getLastHitTime)
                    .orderByDesc(BizKbSearchCache::getCreateTime)
                    .last("limit " + RECENT_LIMIT));
            for (BizKbSearchCache row : rows) {
                KbSearchCacheStatsVO.RecentEntry item = new KbSearchCacheStatsVO.RecentEntry();
                item.setQueryText(row.getQueryText());
                item.setLibId(row.getLibId());
                item.setTopK(row.getTopK());
                item.setMethod(row.getMethod());
                item.setHitCount(row.getHitCount());
                item.setCreateTime(row.getCreateTime());
                item.setLastHitTime(row.getLastHitTime());
                item.setExpireTime(row.getExpireTime());
                recent.add(item);
            }
        } catch (Exception e) {
            log.warn("检索缓存统计读取失败，返回进程内统计：{}", e.getMessage());
            vo.setL2Entries(0L);
        }
        vo.setRecent(recent);
        return vo;
    }

    private Map<String, String> readParams() {
        Map<String, String> values = new HashMap<>();
        try {
            List<SysParam> params = paramMapper.selectParams(PARAM_KEYS);
            if (params != null) {
                for (SysParam param : params) {
                    if (param.getParamKey() != null && param.getParamValue() != null) {
                        values.put(param.getParamKey(), param.getParamValue().trim());
                    }
                }
            }
        } catch (Exception e) {
            log.warn("检索缓存参数读取失败，回落默认值：{}", e.getMessage());
        }
        return values;
    }

    private Config config() {
        Map<String, String> values = readParams();
        return new Config(
                boolValue(values.get(KEY_ENABLED), DEFAULT_ENABLED),
                clamp(intValue(values.get(KEY_L1_TTL), DEFAULT_L1_TTL_SECONDS), L1_TTL_MIN, L1_TTL_MAX),
                clamp(intValue(values.get(KEY_L2_TTL), DEFAULT_L2_TTL_SECONDS), L2_TTL_MIN, L2_TTL_MAX),
                clamp(intValue(values.get(KEY_MAX_ENTRIES), DEFAULT_MAX_ENTRIES), MAX_ENTRIES_MIN, MAX_ENTRIES_MAX));
    }

    private void trimL1(int maxEntries, long nowMs) {
        if (l1.size() <= maxEntries) {
            return;
        }
        l1.entrySet().removeIf(entry -> entry.getValue().expireAt() <= nowMs);
        if (l1.size() <= maxEntries) {
            return;
        }
        int remove = l1.size() - maxEntries;
        for (String key : new ArrayList<>(l1.keySet())) {
            if (remove-- <= 0) {
                break;
            }
            l1.remove(key);
        }
    }

    private int intValue(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            log.warn("检索缓存参数值非法，回落默认值：raw={}，默认={}", raw, fallback);
            return fallback;
        }
    }

    private boolean boolValue(String raw, boolean fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        if ("true".equalsIgnoreCase(raw) || "1".equals(raw.trim())) {
            return true;
        }
        if ("false".equalsIgnoreCase(raw) || "0".equals(raw.trim())) {
            return false;
        }
        log.warn("检索缓存开关参数值非法，回落默认值：raw={}，默认={}", raw, fallback);
        return fallback;
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private String truncate(String query) {
        if (query == null) {
            return "";
        }
        String text = query.trim();
        return text.length() > 500 ? text.substring(0, 500) : text;
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("当前运行环境不支持 SHA-256", e);
        }
    }



    private record L1Entry(Long libId, List<KbSearchResultVO> results, long expireAt) {
    }
}
