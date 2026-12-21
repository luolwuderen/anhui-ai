package cn.com.css.biz.dify;

import cn.com.css.system.audit.AuditService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Dify 工具接口的访问审计与基础限流。
 *
 * <p>该组接口在 Spring Security 中按服务间调用设计为免平台登录态，由 Controller 校验
 * {@code X-Dify-Tool-Token}。过滤器只处理 {@code /api/dify/tools/**}，按直连来源 IP 做
 * 固定窗口限流，并在请求结束后写入审计日志（包含 401/429/503 等失败状态）。
 */
@Component
public class DifyToolAccessFilter extends OncePerRequestFilter {

    private static final String PATH_PREFIX = "/api/dify/tools";
    private static final long WINDOW_MILLIS = 60_000L;

    private final AuditService auditService;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    @Value("${dify.tool.rate-limit-per-minute:600}")
    private int rateLimitPerMinute;

    public DifyToolAccessFilter(AuditService auditService) {
        this.auditService = auditService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(PATH_PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        long start = System.currentTimeMillis();
        String clientKey = request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();

        RateDecision decision = tryAcquire(clientKey, start);
        if (rateLimitPerMinute > 0) {
            response.setHeader("X-RateLimit-Limit", String.valueOf(rateLimitPerMinute));
            response.setHeader("X-RateLimit-Remaining", String.valueOf(decision.remaining()));
        }

        if (!decision.allowed()) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write("{\"error\":\"Dify 工具接口请求过于频繁，请稍后重试\"}");
            writeAudit(request, HttpStatus.TOO_MANY_REQUESTS.value(),
                    System.currentTimeMillis() - start, "RATE_LIMITED");
            return;
        }

        try {
            filterChain.doFilter(request, response);
        } finally {
            writeAudit(request, response.getStatus(), System.currentTimeMillis() - start, null);
        }
    }

    private RateDecision tryAcquire(String key, long now) {
        if (rateLimitPerMinute <= 0) {
            return new RateDecision(true, -1);
        }
        Window window = windows.compute(key, (ignored, old) -> {
            if (old == null || now - old.windowStart >= WINDOW_MILLIS) {
                return new Window(now);
            }
            old.count.incrementAndGet();
            return old;
        });
        cleanupExpired(now);
        int count = window.count.get();
        return new RateDecision(count <= rateLimitPerMinute,
                Math.max(0, rateLimitPerMinute - count));
    }

    private void cleanupExpired(long now) {
        if (windows.size() < 5_000) {
            return;
        }
        windows.entrySet().removeIf(entry -> now - entry.getValue().windowStart >= WINDOW_MILLIS);
    }

    private void writeAudit(HttpServletRequest request, int status, long costMs, String extra) {
        ServletRequestAttributes attributes = new ServletRequestAttributes(request);
        RequestContextHolder.setRequestAttributes(attributes);
        try {
            String path = request.getRequestURI();
            String action = request.getMethod() + " " + path;
            String result = status < 400 ? "SUCCESS" : "FAIL";
            String detail = "status=" + status
                    + "; costMs=" + costMs
                    + (extra == null ? "" : "; reason=" + extra);
            if (detail.length() > 480) {
                detail = detail.substring(0, 480);
            }
            auditService.record("Dify工具接口", action, "DifyToolAccessFilter", result, detail);
        } catch (RuntimeException ignored) {
            // 审计失败不能影响工具接口主链路；审计服务内部已有失败兜底。
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    private record RateDecision(boolean allowed, int remaining) {
    }

    private static final class Window {
        private final long windowStart;
        private final AtomicInteger count;

        private Window(long windowStart) {
            this.windowStart = windowStart;
            this.count = new AtomicInteger(1);
        }
    }
}
