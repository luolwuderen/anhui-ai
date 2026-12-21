package cn.com.css.auth.filter;

import cn.com.css.auth.provider.AuthorityProvider;
import cn.com.css.auth.service.JwtService;
import cn.com.css.auth.LoginUser;
import cn.com.css.auth.SessionGuard;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthFilter.class);
    private static final String PREFIX = "Bearer ";
    private final JwtService jwtService;
    private final ObjectProvider<AuthorityProvider> authorityProvider;
    private final ObjectProvider<SessionGuard> sessionGuard;

    public JwtAuthFilter(JwtService jwtService, ObjectProvider<AuthorityProvider> authorityProvider,
                         ObjectProvider<SessionGuard> sessionGuard) {
        this.jwtService = jwtService;
        this.authorityProvider = authorityProvider;
        this.sessionGuard = sessionGuard;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(PREFIX)) {
            try {
                LoginUser user = jwtService.parse(header.substring(PREFIX.length()));
                refreshAuthority(user);
                if (rejectBySession(request, response, user)) {
                    return;
                }
                var authorities = new java.util.ArrayList<SimpleGrantedAuthority>();
                user.getRoles().forEach(role -> authorities.add(new SimpleGrantedAuthority("ROLE_" + role)));
                user.getPerms().forEach(perm -> authorities.add(new SimpleGrantedAuthority(perm)));
                var authentication = new UsernamePasswordAuthenticationToken(user, null, authorities);
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (Exception ignored) {
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }

    /**
     * 会话校验：被并发登录挤出、空闲超时的令牌直接失效；首次登录未改密时仅放行认证类接口。
     */
    private boolean rejectBySession(HttpServletRequest request, HttpServletResponse response,
                                    LoginUser user) throws IOException {
        SessionGuard guard = sessionGuard.getIfAvailable();
        if (guard == null || user.getTokenId() == null) {
            return false;
        }
        SessionGuard.GuardResult result = guard.check(user.getUserId(), user.getTokenId());
        if (result == null || result.state() == SessionGuard.GuardResult.State.OK) {
            return false;
        }
        if (result.state() == SessionGuard.GuardResult.State.PASSWORD_CHANGE_REQUIRED
                && request.getRequestURI().startsWith("/api/auth/")) {
            return false;
        }
        response.setStatus(result.state() == SessionGuard.GuardResult.State.UNAUTHORIZED ? 401 : 428);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":"
                + (result.state() == SessionGuard.GuardResult.State.UNAUTHORIZED ? 401 : 428)
                + ",\"message\":\"" + result.message() + "\"}");
        return true;
    }

    /**
     * 优先使用数据源中的最新授权，读取失败时回退到令牌内的授权，保证鉴权链路可用。
     */
    private void refreshAuthority(LoginUser user) {
        AuthorityProvider provider = authorityProvider.getIfAvailable();
        if (provider == null) {
            return;
        }
        try {
            AuthorityProvider.Snapshot snapshot = provider.load(user.getUserId());
            if (snapshot != null) {
                user.setRoles(snapshot.roles() == null ? new java.util.ArrayList<>() : snapshot.roles());
                user.setPerms(snapshot.perms() == null ? new java.util.ArrayList<>() : snapshot.perms());
            }
        } catch (Exception e) {
            log.warn("权限实时刷新失败，本次请求回退至令牌内权限: {}", e.getMessage());
        }
    }
}
