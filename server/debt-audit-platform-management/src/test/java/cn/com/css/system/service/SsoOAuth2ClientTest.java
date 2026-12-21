package cn.com.css.system.service;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.audit.component.SsoOAuth2Client;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SsoOAuth2ClientTest {

    private final SsoOAuth2Client client = new SsoOAuth2Client();

    @Test
    @DisplayName("令牌响应可解析 access_token 与 id_token")
    void shouldParseTokenResponse() {
        var token = client.parseTokenResponse(
                "{\"access_token\":\"AT-1\",\"id_token\":\"ID-1\",\"token_type\":\"Bearer\"}");

        assertThat(token.accessToken()).isEqualTo("AT-1");
        assertThat(token.idToken()).isEqualTo("ID-1");
    }

    @Test
    @DisplayName("令牌端点返回 error 时透传错误描述")
    void shouldRejectTokenError() {
        assertThatThrownBy(() -> client.parseTokenResponse(
                "{\"error\":\"invalid_grant\",\"error_description\":\"授权码已失效\"}"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("授权码已失效");
    }

    @Test
    @DisplayName("令牌响应缺少令牌时拒绝登录")
    void shouldRejectTokenWithoutTokens() {
        assertThatThrownBy(() -> client.parseTokenResponse("{\"token_type\":\"Bearer\"}"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未返回令牌");
    }

    @Test
    @DisplayName("未配置 userinfo 时从 id_token 载荷解析账号")
    void shouldExtractUsernameFromIdToken() {
        String payload = "{\"sub\":\"1001\",\"preferred_username\":\"bizuser\"}";
        String idToken = "eyJhbGciOiJSUzI1NiJ9."
                + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8))
                + ".signature";

        assertThat(client.usernameFromIdToken(idToken, "preferred_username")).isEqualTo("bizuser");
    }

    @Test
    @DisplayName("id_token 缺少配置的账号字段时拒绝登录")
    void shouldRejectIdTokenWithoutConfiguredField() {
        String payload = "{\"sub\":\"1001\"}";
        String idToken = "header."
                + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8))
                + ".signature";

        assertThatThrownBy(() -> client.usernameFromIdToken(idToken, "preferred_username"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未包含登录账号");
    }

    @Test
    @DisplayName("userinfo 返回 data 包装结构时可解析账号")
    void shouldExtractClaimFromDataWrapper() {
        assertThat(client.extractClaim(
                "{\"code\":0,\"data\":{\"uid\":\"auditadmin\"}}", "uid", "未返回账号"))
                .isEqualTo("auditadmin");
    }
}
