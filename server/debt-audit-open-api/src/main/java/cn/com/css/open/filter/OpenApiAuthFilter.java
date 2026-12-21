package cn.com.css.open.filter;

import cn.com.css.common.tenant.TenantContext;
import cn.com.css.open.entity.SysOpenApp;
import cn.com.css.open.service.OpenApiLogService;
import cn.com.css.open.service.OpenApiRateLimitService;
import cn.com.css.open.service.OpenAppService;
import cn.com.css.open.service.OpenTokenService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 开放接口鉴权过滤器（T11-13）：仅作用于 /api/open/**，由 Spring Security 放行后接管。
 *
 * <p>职责链：解析 Bearer 令牌 → 校验应用与绑定租户 → 限流 → 绑定租户上下文 → 记录调用日志。
 * 令牌换取接口 {@code POST /api/open/v1/auth/token} 本身无需令牌，直接放行。
 */
@Component
public class OpenApiAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(OpenApiAuthFilter.class);

    /** 请求属性：当前开放应用，供控制器按需读取。 */
    public static final String APP_ATTRIBUTE = "openApiApp";

    private static final String PREFIX = "Bearer ";
    private static final String PATH_PREFIX = "/api/open/";
    private static final String TOKEN_PATH = "/api/open/v1/auth/token";
    /** 最近访问时间写库节流：同一应用 60 秒内只更新一次。 */
    private static final long TOUCH_INTERVAL_MS = 60_000L;

    private final OpenTokenService tokenService;
    private final OpenAppService appService;
    private final OpenApiRateLimitService rateLimitService;
    private final OpenApiLogService logService;

    private final Map<Long, Long> lastTouch = new ConcurrentHashMap<>();

    public OpenApiAuthFilter(OpenTokenService tokenService, OpenAppService appService,
                             OpenApiRateLimitService rateLimitService, OpenApiLogService logService) {
        this.tokenService = tokenService;
        this.appService = appService;
        this.rateLimitService = rateLimitService;
        this.logService = logService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(PATH_PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (TOKEN_PATH.equals(request.getRequestURI()) || "OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }
        long start = System.currentTimeMillis();
        String appKey = null;
        Long tenantId = null;
        SysOpenApp app = null;
        int status = 200;
        try {
            String header = request.getHeader("Authorization");
            if (header == null || !header.startsWith(PREFIX)) {
                status = 401;
                writeError(response, 401, "缺少访问令牌，请先调用 /api/open/v1/auth/token 换取");
                return;
            }
            OpenTokenService.OpenToken token;
            try {
                token = tokenService.parse(header.substring(PREFIX.length()).trim());
            } catch (OpenTokenService.InvalidTokenException e) {
                status = 401;
                writeError(response, 401, "访问令牌无效或已过期");
                return;
            }
            appKey = token.appKey();
            tenantId = token.tenantId();
            app = appService.findByKey(appKey);
            if (app == null || app.getStatus() == null || app.getStatus() != SysOpenApp.STATUS_ENABLED
                    || !Objects.equals(app.getTenantId(), tenantId)) {
                status = 401;
                writeError(response, 401, "应用不存在、已停用或令牌与绑定租户不一致");
                return;
            }

            OpenApiRateLimitService.RateLimitDecision decision = rateLimitService.acquire(app);
            response.setHeader("X-RateLimit-Limit", String.valueOf(decision.limit()));
            response.setHeader("X-RateLimit-Window", String.valueOf(decision.windowSeconds()));
            if (decision.degraded()) {
                response.setHeader("X-RateLimit-Mode", "local");
            }
            if (!decision.allowed()) {
                status = 429;
                response.setHeader("Retry-After", String.valueOf(decision.retryAfterSeconds()));
                writeError(response, 429,
                        "调用超过限流额度，请在 " + decision.retryAfterSeconds() + " 秒后重试");
                return;
            }

            request.setAttribute(APP_ATTRIBUTE, app);
            TenantContext.set(tenantId);
            filterChain.doFilter(request, response);
            status = response.getStatus();
        } catch (Exception e) {
            log.error("开放接口请求处理异常：path={}", request.getRequestURI(), e);
            if (!response.isCommitted()) {
                status = 500;
                writeError(response, 500, "开放接口服务异常");
            }
        } finally {
            TenantContext.clear();
            touchAccess(app);
            logService.record(appKey, tenantId, request.getMethod(), request.getRequestURI(),
                    status, System.currentTimeMillis() - start, clientIp(request));
        }
    }

    private void touchAccess(SysOpenApp app) {
        if (app == null || app.getId() == null) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = lastTouch.get(app.getId());
        if (last != null && now - last < TOUCH_INTERVAL_MS) {
            return;
        }
        lastTouch.put(app.getId(), now);
        try {
            appService.touchAccess(app);
        } catch (Exception e) {
            log.debug("开放应用最近访问时间更新失败：{}", e.getMessage());
        }
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private void writeError(HttpServletResponse response, int code, String message) throws IOException {
        response.setStatus(code);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":" + code + ",\"message\":\"" + message + "\"}");
    }
}
