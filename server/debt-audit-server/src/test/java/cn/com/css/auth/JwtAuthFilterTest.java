package cn.com.css.auth;

import cn.com.css.auth.filter.JwtAuthFilter;
import cn.com.css.auth.provider.AuthorityProvider;
import cn.com.css.auth.service.JwtService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtAuthFilterTest {

    @Mock
    private JwtService jwtService;
    @Mock
    private ObjectProvider<AuthorityProvider> providerLookup;
    @Mock
    private ObjectProvider<SessionGuard> sessionGuardLookup;
    @Mock
    private AuthorityProvider authorityProvider;
    @Mock
    private FilterChain filterChain;

    private JwtAuthFilter filter;

    @BeforeEach
    void setUp() {
        filter = new JwtAuthFilter(jwtService, providerLookup, sessionGuardLookup);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("每次请求都用数据源中的最新角色与权限点覆盖令牌内权限")
    void shouldRefreshAuthoritiesFromProvider() throws Exception {
        LoginUser user = loginUser(List.of("BIZ_USER"), List.of("home:view"));
        when(jwtService.parse("token-a")).thenReturn(user);
        when(providerLookup.getIfAvailable()).thenReturn(authorityProvider);
        when(authorityProvider.load(9L))
                .thenReturn(new AuthorityProvider.Snapshot(List.of("SYS_ADMIN"), List.of("task:list", "task:create")));

        filter.doFilter(requestWith("token-a"), new MockHttpServletResponse(), filterChain);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authentication).isNotNull();
        assertThat(authorities(authentication))
                .containsExactlyInAnyOrder("ROLE_SYS_ADMIN", "task:list", "task:create");
        assertThat(user.getRoles()).containsExactly("SYS_ADMIN");
        assertThat(user.getPerms()).containsExactly("task:list", "task:create");
    }

    @Test
    @DisplayName("权限被全部回收后同一令牌立即失效")
    void shouldDropAuthoritiesWhenProviderReturnsEmpty() throws Exception {
        LoginUser user = loginUser(List.of("BIZ_USER"), List.of("task:list"));
        when(jwtService.parse("token-b")).thenReturn(user);
        when(providerLookup.getIfAvailable()).thenReturn(authorityProvider);
        when(authorityProvider.load(9L)).thenReturn(new AuthorityProvider.Snapshot(List.of(), List.of()));

        filter.doFilter(requestWith("token-b"), new MockHttpServletResponse(), filterChain);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authorities(authentication)).isEmpty();
        assertThat(user.getPerms()).isEmpty();
    }

    @Test
    @DisplayName("读取权限失败时回退到令牌内权限，不影响本次请求鉴权")
    void shouldFallbackToTokenWhenProviderFails() throws Exception {
        LoginUser user = loginUser(List.of("BIZ_USER"), List.of("home:view"));
        when(jwtService.parse("token-c")).thenReturn(user);
        when(providerLookup.getIfAvailable()).thenReturn(authorityProvider);
        when(authorityProvider.load(9L)).thenThrow(new IllegalStateException("db down"));

        filter.doFilter(requestWith("token-c"), new MockHttpServletResponse(), filterChain);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authorities(authentication)).containsExactlyInAnyOrder("ROLE_BIZ_USER", "home:view");
        verify(filterChain).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("没有权限提供者时按令牌内权限鉴权")
    void shouldUseTokenClaimsWhenNoProvider() throws Exception {
        LoginUser user = loginUser(List.of("AUDIT_ADMIN"), List.of("report:list"));
        when(jwtService.parse("token-d")).thenReturn(user);
        when(providerLookup.getIfAvailable()).thenReturn(null);

        filter.doFilter(requestWith("token-d"), new MockHttpServletResponse(), filterChain);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authorities(authentication)).containsExactlyInAnyOrder("ROLE_AUDIT_ADMIN", "report:list");
    }

    @Test
    @DisplayName("令牌无效时不写入认证上下文，但请求继续向下执行")
    void shouldClearContextWhenTokenInvalid() throws Exception {
        when(jwtService.parse("bad")).thenThrow(new IllegalArgumentException("invalid token"));

        filter.doFilter(requestWith("bad"), new MockHttpServletResponse(), filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(filterChain).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        verify(providerLookup, never()).getIfAvailable();
    }

    @Test
    @DisplayName("未携带 Bearer 令牌时不做解析")
    void shouldSkipWhenNoBearerHeader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();

        filter.doFilter(request, new MockHttpServletResponse(), filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(jwtService, never()).parse(org.mockito.ArgumentMatchers.anyString());
    }

    private LoginUser loginUser(List<String> roles, List<String> perms) {
        LoginUser user = new LoginUser();
        user.setUserId(9L);
        user.setUsername("bizuser");
        user.setRealName("张伟");
        user.setDeptId(3L);
        user.setRoles(new ArrayList<>(roles));
        user.setPerms(new ArrayList<>(perms));
        return user;
    }

    private MockHttpServletRequest requestWith(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        return request;
    }

    private List<String> authorities(Authentication authentication) {
        return authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
    }
}
