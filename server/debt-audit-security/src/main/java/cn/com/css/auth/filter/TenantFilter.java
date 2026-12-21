package cn.com.css.auth.filter;

import cn.com.css.auth.LoginUser;
import cn.com.css.auth.TenantResolver;
import cn.com.css.common.exception.BizException;
import cn.com.css.common.tenant.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 租户上下文过滤器（T11-12）：在令牌解析之后、业务处理之前绑定当前租户，
 * 请求结束后清理，避免线程复用导致租户串号。
 */
@Component
public class TenantFilter extends OncePerRequestFilter {

    public static final String TENANT_HEADER = "X-Tenant-Id";

    private final ObjectProvider<TenantResolver> tenantResolver;

    public TenantFilter(ObjectProvider<TenantResolver> tenantResolver) {
        this.tenantResolver = tenantResolver;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication != null && authentication.getPrincipal() instanceof LoginUser user) {
                TenantResolver resolver = tenantResolver.getIfAvailable();
                Long tenantId = resolver == null
                        ? fallback(user)
                        : resolver.resolveTenant(user, request.getHeader(TENANT_HEADER));
                TenantContext.set(tenantId == null ? TenantContext.DEFAULT_TENANT_ID : tenantId);
            }
            filterChain.doFilter(request, response);
        } catch (BizException e) {
            response.setStatus(403);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":403,\"message\":\"" + e.getMessage() + "\"}");
        } finally {
            TenantContext.clear();
        }
    }

    private Long fallback(LoginUser user) {
        return user.getTenantId() == null ? TenantContext.DEFAULT_TENANT_ID : user.getTenantId();
    }
}
