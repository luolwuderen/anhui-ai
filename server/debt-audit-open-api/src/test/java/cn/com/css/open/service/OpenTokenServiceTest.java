package cn.com.css.open.service;

import cn.com.css.auth.config.JwtProperties;
import cn.com.css.open.service.impl.OpenTokenServiceImpl;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import javax.crypto.SecretKey;

class OpenTokenServiceTest {

    private static final String SECRET = "debt-audit-ai-platform-jwt-secret-key-2026-change-me";

    private OpenTokenService service(int expireMinutes) {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(SECRET);
        OpenApiSettingService settingService = mock(OpenApiSettingService.class);
        when(settingService.current()).thenReturn(new OpenApiSettingService.OpenApiSettings(
                expireMinutes, 60, 60, 30));
        return new OpenTokenServiceImpl(properties, settingService);
    }

    @Test
    @DisplayName("签发后可解析出应用与绑定租户，有效期取自参数")
    void shouldIssueAndParse() {
        OpenTokenService service = service(15);

        OpenTokenService.IssuedToken issued = service.issue("akabc", 2L);
        OpenTokenService.OpenToken parsed = service.parse(issued.accessToken());

        assertThat(parsed.appKey()).isEqualTo("akabc");
        assertThat(parsed.tenantId()).isEqualTo(2L);
        assertThat(issued.expiresIn()).isEqualTo(15 * 60L);
    }

    @Test
    @DisplayName("平台用户令牌不能用于开放接口：缺少 typ=open 标记直接拒绝")
    void shouldRejectUserToken() {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        String userToken = Jwts.builder()
                .subject("1")
                .claim("username", "admin")
                .claim("tenantId", 1)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(key)
                .compact();

        assertThatThrownBy(() -> service(30).parse(userToken))
                .isInstanceOf(OpenTokenService.InvalidTokenException.class);
    }

    @Test
    @DisplayName("其他密钥签发或格式非法的令牌一律按无效处理")
    void shouldRejectTamperedToken() {
        OpenTokenService service = service(30);
        SecretKey otherKey = Keys.hmacShaKeyFor(
                "another-secret-key-for-open-api-test-0123456789".getBytes(StandardCharsets.UTF_8));
        String foreign = Jwts.builder()
                .subject("akabc")
                .claim("typ", OpenTokenService.TOKEN_TYPE)
                .claim("tenantId", 1)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(otherKey)
                .compact();

        assertThatThrownBy(() -> service.parse(foreign))
                .isInstanceOf(OpenTokenService.InvalidTokenException.class);
        assertThatThrownBy(() -> service.parse("not-a-token"))
                .isInstanceOf(OpenTokenService.InvalidTokenException.class);
    }
}
