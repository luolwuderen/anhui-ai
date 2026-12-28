package cn.com.css.config;

import cn.com.css.auth.config.SecurityConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.web.firewall.HttpFirewall;
import org.springframework.security.web.firewall.RequestRejectedException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DifyEncodedSlashFirewallTest {

    private final HttpFirewall firewall = new SecurityConfig().httpFirewall();

    @Test
    @DisplayName("/dify 代理路径允许供应商 ID 中的编码斜杠")
    void allowsEncodedSlashAndModelColonUnderDifyProxy() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET",
                "/dify/console/api/model-providers/langgenius%2Follama%2Follama/models/parameter-rules");
        request.setQueryString("model=qwen3%3A8b");

        assertThat(firewall.getFirewalledRequest(request)).isNotNull();
    }

    @Test
    @DisplayName("非 /dify 路径仍拒绝编码斜杠")
    void rejectsEncodedSlashOutsideDifyProxy() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/demo%2Fid");

        assertThatThrownBy(() -> firewall.getFirewalledRequest(request))
                .isInstanceOf(RequestRejectedException.class);
    }
}
