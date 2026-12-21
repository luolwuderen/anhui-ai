package cn.com.css.open.limiter;

import cn.com.css.open.service.OpenApiRateLimiter;
import org.springframework.stereotype.Component;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 进程内固定窗口限流（T11-13 降级实现）：Redis 不可用时兜底。
 *
 * <p>仅在单实例内生效，多实例部署时配额按实例放大，文档需明确要求接入 Redis。
 */
@Component
public class InMemoryOpenApiRateLimiter implements OpenApiRateLimiter {

    private static final int CLEAN_THRESHOLD = 2048;

    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    @Override
    public long increment(String key, int windowSeconds) {
        int windowIndex = (int) (System.currentTimeMillis() / 1000 / Math.max(windowSeconds, 1));
        Window window = windows.compute(key, (k, previous) ->
                previous == null || previous.windowIndex != windowIndex
                        ? new Window(windowIndex, 1L)
                        : new Window(windowIndex, previous.count + 1));
        if (windows.size() > CLEAN_THRESHOLD) {
            removeExpired(windowIndex);
        }
        return window.count;
    }

    private void removeExpired(int windowIndex) {
        Iterator<Map.Entry<String, Window>> iterator = windows.entrySet().iterator();
        while (iterator.hasNext()) {
            if (iterator.next().getValue().windowIndex != windowIndex) {
                iterator.remove();
            }
        }
    }

    private record Window(int windowIndex, long count) {
    }
}
