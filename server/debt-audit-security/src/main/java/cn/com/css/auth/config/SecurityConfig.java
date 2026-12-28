package cn.com.css.auth.config;

import cn.com.css.auth.filter.JwtAuthFilter;
import cn.com.css.auth.filter.TenantFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.web.firewall.FirewalledRequest;
import org.springframework.security.web.firewall.HttpFirewall;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.security.web.firewall.StrictHttpFirewall;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthFilter jwtAuthFilter,
                                                   TenantFilter tenantFilter) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                // 编排页以同源 iframe 嵌入 /dify/**，默认 DENY 会阻断嵌入；同源场景放开到 SAMEORIGIN
                .headers(h -> h.frameOptions(f -> f.sameOrigin()))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/api/auth/login", "/api/auth/login-config", "/api/auth/captcha",
                                "/api/auth/sso/**", "/api/auth/plugins/**",
                                "/error", "/actuator/**").permitAll()
                        // 开放接口（T11-13）：由 OpenApiAuthFilter 按 AppKey/AppSecret 换发的令牌独立鉴权
                        .requestMatchers("/api/open/**").permitAll()
                        // Dify 编排页同源代理：浏览器 iframe 不携带平台令牌，代理自身按 dify.proxy.* 决定转发目标
                        .requestMatchers("/dify", "/dify/**").permitAll()
                        // Dify 工具接口：由 X-Dify-Tool-Token（或 Bearer）独立鉴权
                        .requestMatchers("/api/dify/tools/**").permitAll()
                        // 接口文档（T11-13）：springdoc 自动生成，生产环境可通过配置关闭
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((request, response, ex) -> {
                            response.setStatus(401);
                            response.setContentType("application/json;charset=UTF-8");
                            response.getWriter().write("{\"code\":401,\"message\":\"未登录或登录已过期\"}");
                        })
                        .accessDeniedHandler((request, response, ex) -> {
                            response.setStatus(403);
                            response.setContentType("application/json;charset=UTF-8");
                            response.getWriter().write("{\"code\":403,\"message\":\"无访问权限\"}");
                        }))
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(tenantFilter, JwtAuthFilter.class);
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Dify 会把供应商标识中的 “/” 编码成 “%2F” 放在 /dify 代理路径中；仅对该前缀放宽编码斜杠限制，
     * 其他接口继续使用默认 StrictHttpFirewall，避免扩大业务接口的路径歧义面。
     */
    @Bean
    public HttpFirewall httpFirewall() {
        StrictHttpFirewall defaultFirewall = new StrictHttpFirewall();
        StrictHttpFirewall difyProxyFirewall = new StrictHttpFirewall();
        difyProxyFirewall.setAllowUrlEncodedSlash(true);
        // Dify 会在 query 中编码模型名里的冒号（如 qwen3%3A8b），需允许正常的百分号编码字符。
        difyProxyFirewall.setAllowUrlEncodedPercent(true);
        return new HttpFirewall() {
            @Override
            public FirewalledRequest getFirewalledRequest(HttpServletRequest request)
                    throws RequestRejectedException {
                return selectFirewall(request).getFirewalledRequest(request);
            }

            @Override
            public HttpServletResponse getFirewalledResponse(HttpServletResponse response) {
                return defaultFirewall.getFirewalledResponse(response);
            }

            private StrictHttpFirewall selectFirewall(HttpServletRequest request) {
                String uri = request.getRequestURI();
                String contextPath = request.getContextPath();
                if (contextPath != null && !contextPath.isEmpty() && uri != null
                        && uri.startsWith(contextPath)) {
                    uri = uri.substring(contextPath.length());
                }
                return uri != null && (uri.equals("/dify") || uri.startsWith("/dify/"))
                        ? difyProxyFirewall : defaultFirewall;
            }
        };
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(List.of("*"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
