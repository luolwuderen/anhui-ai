package cn.com.css.open.limiter;

import cn.com.css.open.service.OpenApiRateLimiter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Redis 分布式固定窗口限流（T11-13）：INCR 与 EXPIRE 在同一脚本内原子执行。
 *
 * <p>计数键按「应用 + 窗口序号」隔离，窗口结束自然过期，无需额外清理。
 */
@Component
public class RedisOpenApiRateLimiter implements OpenApiRateLimiter {

    private static final RedisScript<Long> SCRIPT = new DefaultRedisScript<>(
            "local current = redis.call('INCR', KEYS[1])\n"
                    + "if current == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end\n"
                    + "return current",
            Long.class);

    private final ObjectProvider<StringRedisTemplate> templateProvider;

    public RedisOpenApiRateLimiter(ObjectProvider<StringRedisTemplate> templateProvider) {
        this.templateProvider = templateProvider;
    }

    @Override
    public long increment(String key, int windowSeconds) {
        StringRedisTemplate template = templateProvider.getIfAvailable();
        if (template == null) {
            throw new IllegalStateException("Redis 未配置，无法使用分布式限流");
        }
        // 过期时间多留 1 秒，避免窗口边界上计数键提前消失
        Long current = template.execute(SCRIPT, List.of(key), String.valueOf(windowSeconds + 1));
        return current == null ? 0L : current;
    }
}
