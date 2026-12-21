package cn.com.css.biz.dify;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DifyConfigTest {

    @Test
    @DisplayName("三项运行参数齐全才算已配置")
    void shouldRequireApiUrlAppIdAndKey() {
        assertThat(config("", "app-1", "app-key").configured()).isFalse();
        assertThat(config("http://dify.local/v1", "", "app-key").configured()).isFalse();
        assertThat(config("http://dify.local/v1", "app-1", "").configured()).isFalse();
        assertThat(config("http://dify.local/v1", "app-1", "app-key").configured()).isTrue();
    }

    @Test
    @DisplayName("接口地址补齐 /v1 且去掉尾部斜杠")
    void shouldNormalizeApiRoot() {
        assertThat(config("http://dify.local", "app-1", "k").apiRoot()).isEqualTo("http://dify.local/v1");
        assertThat(config("http://dify.local/", "app-1", "k").apiRoot()).isEqualTo("http://dify.local/v1");
        assertThat(config("http://dify.local/v1/", "app-1", "k").apiRoot()).isEqualTo("http://dify.local/v1");
    }

    @Test
    @DisplayName("未启用或缺少控制台地址时不给出嵌入地址")
    void shouldBuildEmbedUrlOnlyWhenEnabled() {
        DifyConfig disabled = new DifyConfig(false, "http://dify.local", "http://dify.local/v1",
                "app-1", "k", "debt-audit", 120, false, "", false, "");
        assertThat(disabled.embedUrl()).isEmpty();

        DifyConfig enabled = new DifyConfig(true, "http://dify.local/", "http://dify.local/v1",
                "app-1", "k", "debt-audit", 120, false, "", false, "");
        assertThat(enabled.embedUrl()).isEqualTo("http://dify.local/app/app-1/workflow");

        DifyConfig noConsole = new DifyConfig(true, "", "http://dify.local/v1",
                "app-1", "k", "debt-audit", 120, false, "", false, "");
        assertThat(noConsole.embedUrl()).isEmpty();
    }

    @Test
    @DisplayName("开启同源代理后嵌入地址改为本站相对路径，且不要求控制台地址")
    void shouldUseSameOriginEmbedUrlWhenProxyEnabled() {
        DifyConfig proxied = new DifyConfig(true, "", "http://dify.local/v1",
                "app-1", "k", "debt-audit", 120, true, "http://127.0.0.1:8088", false, "");
        assertThat(proxied.embedUrl()).isEqualTo("/dify/app/app-1/workflow");
        assertThat(proxied.proxyRoot()).isEqualTo("http://127.0.0.1:8088");
    }

    @Test
    @DisplayName("代理目标缺省时回落控制台地址，关闭代理时返回空")
    void shouldFallbackProxyTargetToConsoleUrl() {
        DifyConfig noTarget = new DifyConfig(true, "http://dify.local/", "http://dify.local/v1",
                "app-1", "k", "debt-audit", 120, true, "", false, "");
        assertThat(noTarget.proxyRoot()).isEqualTo("http://dify.local");

        DifyConfig closed = new DifyConfig(true, "http://dify.local/", "http://dify.local/v1",
                "app-1", "k", "debt-audit", 120, false, "http://127.0.0.1:8088", false, "");
        assertThat(closed.proxyRoot()).isEmpty();
    }

    @Test
    @DisplayName("工具接口以令牌是否配置为开关")
    void shouldExposeToolSwitchByToken() {
        DifyConfig blank = new DifyConfig(true, "", "http://dify.local/v1",
                "app-1", "k", "debt-audit", 120, false, "", false, " ");
        assertThat(blank.toolEnabled()).isFalse();

        DifyConfig configured = new DifyConfig(true, "", "http://dify.local/v1",
                "app-1", "k", "debt-audit", 120, false, "", false, "tool-token");
        assertThat(configured.toolEnabled()).isTrue();
    }

    private static DifyConfig config(String apiUrl, String appId, String apiKey) {
        return new DifyConfig(true, "http://dify.local", apiUrl, appId, apiKey,
                "debt-audit", 120, false, "", false, "");
    }
}
