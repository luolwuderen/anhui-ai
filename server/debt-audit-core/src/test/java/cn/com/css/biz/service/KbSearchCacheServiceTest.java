package cn.com.css.biz.service;

import cn.com.css.biz.dto.KbSearchCacheStatsVO;
import cn.com.css.biz.dto.KbSearchResultVO;
import cn.com.css.biz.entity.BizKbSearchCache;
import cn.com.css.biz.mapper.BizKbSearchCacheMapper;
import cn.com.css.biz.service.impl.KbSearchCacheServiceImpl;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class KbSearchCacheServiceTest {

    @Mock
    private SysParamMapper paramMapper;
    @Mock
    private BizKbSearchCacheMapper cacheMapper;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @DisplayName("写入后再次读取命中 L1 缓存，不再查询数据库")
    void shouldHitL1AfterPut() {
        when(paramMapper.selectParams(anyList())).thenReturn(List.of());
        when(cacheMapper.selectOne(any())).thenReturn(null);
        KbSearchCacheService service = service();
        String key = service.key("覆盖倍数", 1L, 5, null);

        service.put(key, "覆盖倍数", 1L, 5, KbService.METHOD_KEYWORD, null, results());

        KbSearchCacheService.CachedSearch cached = service.get(key);
        assertThat(cached).isNotNull();
        assertThat(cached.source()).isEqualTo("L1");
        assertThat(cached.results()).hasSize(1);
        verify(cacheMapper).insert(any(BizKbSearchCache.class));
    }

    @Test
    @DisplayName("L1 未命中时读取 L2，回填 L1 并累加命中次数")
    void shouldHitL2AndBackfillL1() throws Exception {
        when(paramMapper.selectParams(anyList())).thenReturn(List.of());
        String key = "cache-key";
        BizKbSearchCache row = new BizKbSearchCache();
        row.setCacheKey(key);
        row.setLibId(2L);
        row.setTopK(5);
        row.setResultJson(objectMapper.writeValueAsString(results()));
        row.setExpireTime(LocalDateTime.now().plusMinutes(5));
        when(cacheMapper.selectOne(any())).thenReturn(row);
        KbSearchCacheService service = service();

        KbSearchCacheService.CachedSearch cached = service.get(key);

        assertThat(cached).isNotNull();
        assertThat(cached.source()).isEqualTo("L2");
        assertThat(cached.results()).hasSize(1);
        verify(cacheMapper).touch(eq(key), any(LocalDateTime.class));
        assertThat(service.get(key).source()).isEqualTo("L1");
    }

    @Test
    @DisplayName("缓存开关关闭时不读不写缓存")
    void shouldBypassWhenDisabled() {
        when(paramMapper.selectParams(anyList())).thenReturn(List.of(
                param(KbSearchCacheService.KEY_ENABLED, "false")));
        KbSearchCacheService service = service();

        assertThat(service.enabled()).isFalse();
        String key = service.key("覆盖倍数", 1L, 5, null);
        service.put(key, "覆盖倍数", 1L, 5, KbService.METHOD_KEYWORD, null, results());

        assertThat(service.get(key)).isNull();
        verify(cacheMapper, never()).insert(any(BizKbSearchCache.class));
        verify(cacheMapper, never()).selectOne(any());
    }

    @Test
    @DisplayName("参数缺失或非法时回落默认并夹取到合法区间")
    void shouldFallbackAndClampParams() {
        when(paramMapper.selectParams(anyList())).thenReturn(List.of(
                param(KbSearchCacheService.KEY_ENABLED, "unknown"),
                param(KbSearchCacheService.KEY_L1_TTL, "abc"),
                param(KbSearchCacheService.KEY_L2_TTL, "999999999"),
                param(KbSearchCacheService.KEY_MAX_ENTRIES, "1")));
        when(cacheMapper.selectCount(any())).thenReturn(0L);
        when(cacheMapper.selectList(any())).thenReturn(List.of());
        KbSearchCacheService service = service();

        KbSearchCacheStatsVO stats = service.stats();

        assertThat(stats.getEnabled()).isTrue();
        assertThat(stats.getL1TtlSeconds()).isEqualTo(KbSearchCacheService.DEFAULT_L1_TTL_SECONDS);
        assertThat(stats.getL2TtlSeconds()).isEqualTo(KbSearchCacheService.L2_TTL_MAX);
        assertThat(stats.getMaxEntries()).isEqualTo(KbSearchCacheService.MAX_ENTRIES_MIN);
        assertThat(stats.getParamKeys()).hasSize(4);
    }

    @Test
    @DisplayName("索引变更按知识库失效缓存，跨库缓存一并清理")
    void shouldInvalidateLibAndGlobalEntries() {
        when(paramMapper.selectParams(anyList())).thenReturn(List.of());
        when(cacheMapper.selectOne(any())).thenReturn(null);
        when(cacheMapper.selectCount(any())).thenReturn(0L);
        when(cacheMapper.selectList(any())).thenReturn(List.of());
        KbSearchCacheService service = service();
        String libOne = service.key("覆盖倍数", 1L, 5, null);
        String libTwo = service.key("覆盖倍数", 2L, 5, null);
        String global = service.key("覆盖倍数", null, 5, null);
        service.put(libOne, "覆盖倍数", 1L, 5, KbService.METHOD_KEYWORD, null, results());
        service.put(libTwo, "覆盖倍数", 2L, 5, KbService.METHOD_KEYWORD, null, results());
        service.put(global, "覆盖倍数", null, 5, KbService.METHOD_KEYWORD, null, results());

        service.invalidate(1L);

        ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.Wrapper> captor =
                ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.Wrapper.class);
        verify(cacheMapper).delete(captor.capture());
        assertThat(captor.getValue()).isNotNull();
        assertThat(service.get(libOne)).isNull();
        assertThat(service.get(libTwo)).isNotNull();
        assertThat(service.get(global)).isNull();
        KbSearchCacheStatsVO stats = service.stats();
        assertThat(stats.getInvalidations()).isEqualTo(1);
        assertThat(stats.getL1Entries()).isEqualTo(1);
    }

    @Test
    @DisplayName("清空缓存同时清理 L1 与 L2")
    void shouldClearAllEntries() {
        when(paramMapper.selectParams(anyList())).thenReturn(List.of());
        when(cacheMapper.selectOne(any())).thenReturn(null);
        KbSearchCacheService service = service();
        String key = service.key("覆盖倍数", 1L, 5, null);
        service.put(key, "覆盖倍数", 1L, 5, KbService.METHOD_KEYWORD, null, results());

        service.clear();

        assertThat(service.get(key)).isNull();
        verify(cacheMapper).delete(null);
    }

    @Test
    @DisplayName("缓存键随知识库、TopK、向量模型与规范化查询变化")
    void shouldBuildStableCacheKey() {
        KbSearchCacheService service = service();

        assertThat(service.key("  覆盖  倍数 ", 1L, 5, "bge-small-zh"))
                .isEqualTo(service.key("覆盖 倍数", 1L, 5, "bge-small-zh"));
        assertThat(service.key("覆盖倍数", 1L, 5, null))
                .isNotEqualTo(service.key("覆盖倍数", 2L, 5, null))
                .isNotEqualTo(service.key("覆盖倍数", 1L, 10, null))
                .isNotEqualTo(service.key("覆盖倍数", 1L, 5, "bge-small-zh"));
    }

    private KbSearchCacheService service() {
        return new KbSearchCacheServiceImpl(paramMapper, cacheMapper, objectMapper);
    }

    private SysParam param(String key, String value) {
        SysParam param = new SysParam();
        param.setParamKey(key);
        param.setParamValue(value);
        return param;
    }

    private List<KbSearchResultVO> results() {
        KbSearchResultVO vo = new KbSearchResultVO();
        vo.setDocId(5L);
        vo.setDocName("财务评估报告.pdf");
        vo.setContent("项目本息覆盖倍数为 1.26。");
        vo.setScore(0.93);
        vo.setKeywordScore(0.93);
        vo.setMethod(KbService.METHOD_KEYWORD);
        return List.of(vo);
    }
}
