package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 检索缓存看板（T11-05）：运行时参数、L1/L2 规模、命中统计与最近缓存条目。
 * 计数为当前进程运行期累计，L2 条目命中次数持久化在缓存表。
 */
@Data
public class KbSearchCacheStatsVO {

    private Boolean enabled;
    private Integer l1TtlSeconds;
    private Integer l2TtlSeconds;
    private Integer maxEntries;
    /** 当前进程 L1 有效条目数 */
    private Integer l1Entries;
    /** 当前未过期 L2 条目数 */
    private Long l2Entries;
    private Long l1Hits;
    private Long l2Hits;
    private Long misses;
    private Long stores;
    private Long invalidations;
    /** 命中率（百分比，0—100，保留 1 位小数） */
    private Double hitRate;
    /** 参数键，供系统参数页定位 */
    private List<String> paramKeys;
    private String notice;
    private List<RecentEntry> recent;

    @Data
    public static class RecentEntry {
        private String queryText;
        private Long libId;
        private Integer topK;
        private String method;
        private Integer hitCount;
        private LocalDateTime createTime;
        private LocalDateTime lastHitTime;
        private LocalDateTime expireTime;
    }
}
