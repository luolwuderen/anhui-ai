package cn.com.css.system.service;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.audit.component.SsoTicketVerifier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SsoTicketVerifierTest {

    private final SsoTicketVerifier verifier = new SsoTicketVerifier();

    @Test
    @DisplayName("平台返回顶层账号字段时可直接解析")
    void shouldExtractTopLevelUsername() {
        assertThat(verifier.extractUsername("{\"username\":\"bizuser\"}", "username"))
                .isEqualTo("bizuser");
    }

    @Test
    @DisplayName("平台返回 data 包装结构时可解析账号")
    void shouldExtractUsernameFromDataWrapper() {
        assertThat(verifier.extractUsername(
                "{\"code\":200,\"data\":{\"username\":\"auditadmin\"}}", "username"))
                .isEqualTo("auditadmin");
    }

    @Test
    @DisplayName("平台返回 result 包装且自定义账号字段时按配置解析")
    void shouldExtractCustomFieldFromResultWrapper() {
        assertThat(verifier.extractUsername(
                "{\"success\":true,\"result\":{\"account\":\"secadmin\"}}", "account"))
                .isEqualTo("secadmin");
    }

    @Test
    @DisplayName("平台返回 success=false 时以平台提示拒绝")
    void shouldRejectWhenPlatformReportsFailure() {
        assertThatThrownBy(() -> verifier.extractUsername(
                "{\"success\":false,\"message\":\"票据已过期\"}", "username"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("票据已过期");
    }

    @Test
    @DisplayName("平台返回非成功状态码时拒绝")
    void shouldRejectWhenCodeIsNotSuccess() {
        assertThatThrownBy(() -> verifier.extractUsername(
                "{\"code\":401,\"msg\":\"应用未授权\"}", "username"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("应用未授权");
    }

    @Test
    @DisplayName("平台未返回账号字段时拒绝登录")
    void shouldRejectWhenUsernameAbsent() {
        assertThatThrownBy(() -> verifier.extractUsername("{\"code\":200}", "username"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未返回登录账号");
    }

    @Test
    @DisplayName("平台返回非 JSON 内容时提示格式异常")
    void shouldRejectWhenBodyIsNotJson() {
        assertThatThrownBy(() -> verifier.extractUsername("<html>error</html>", "username"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("返回格式异常");
    }
}
