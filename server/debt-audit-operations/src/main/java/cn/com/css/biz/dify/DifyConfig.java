package cn.com.css.biz.dify;

import java.util.ArrayList;
import java.util.List;

/**
 * Dify 工作流接入配置：默认取自 sys_param（category=WORKFLOW），敏感的工具令牌支持
 * 由环境变量/部署密钥覆盖；未配置时 {@link #configured()} 为 false，调用方需降级到本地引擎。
 *
 * <p>同源代理（{@code dify.proxy.*}）用于把编排页嵌到本系统域名下：
 * 浏览器访问 {@code /dify/**}，由本服务反向代理到 Dify 站点，避免跨域 iframe 与端口暴露。
 */
public record DifyConfig(
        boolean enabled,
        String consoleBaseUrl,
        String apiBaseUrl,
        String appId,
        String apiKey,
        String user,
        int timeoutSeconds,
        boolean proxyEnabled,
        String proxyTarget,
        boolean proxyStripPrefix,
        String toolToken,
        String toolTokenPrevious,
        boolean toolWriteEnabled,
        String toolOperator) {

    /** 默认写回操作人：Dify 侧没有登录用户，写入留痕统一记为该名称。 */
    public static final String DEFAULT_TOOL_OPERATOR = "Dify 工作流";

    /** 兼容既有测试与手工构造：不配置轮换期旧令牌，写回默认关闭。 */
    public DifyConfig(boolean enabled, String consoleBaseUrl, String apiBaseUrl,
                      String appId, String apiKey, String user, int timeoutSeconds,
                      boolean proxyEnabled, String proxyTarget, boolean proxyStripPrefix,
                      String toolToken) {
        this(enabled, consoleBaseUrl, apiBaseUrl, appId, apiKey, user, timeoutSeconds,
                proxyEnabled, proxyTarget, proxyStripPrefix, toolToken, "", false, DEFAULT_TOOL_OPERATOR);
    }

    /** 兼容令牌轮换期的构造：写回默认关闭。 */
    public DifyConfig(boolean enabled, String consoleBaseUrl, String apiBaseUrl,
                      String appId, String apiKey, String user, int timeoutSeconds,
                      boolean proxyEnabled, String proxyTarget, boolean proxyStripPrefix,
                      String toolToken, String toolTokenPrevious) {
        this(enabled, consoleBaseUrl, apiBaseUrl, appId, apiKey, user, timeoutSeconds,
                proxyEnabled, proxyTarget, proxyStripPrefix, toolToken, toolTokenPrevious,
                false, DEFAULT_TOOL_OPERATOR);
    }

    /** 当前令牌 + 轮换过渡期内仍允许的上一版令牌。 */
    public List<String> acceptedToolTokens() {
        List<String> tokens = new ArrayList<>(2);
        if (notBlank(toolToken)) {
            tokens.add(toolToken.trim());
        }
        if (notBlank(toolTokenPrevious)) {
            String previous = toolTokenPrevious.trim();
            if (!tokens.contains(previous)) {
                tokens.add(previous);
            }
        }
        return tokens;
    }

    /** 后端调用所需的三项（API 地址、应用、密钥）齐全才视为可用。 */
    public boolean configured() {
        return notBlank(apiBaseUrl) && notBlank(appId) && notBlank(apiKey);
    }

    /**
     * 前端嵌入地址：开启同源代理时返回本站相对路径，否则回落到 Dify 控制台地址。
     *
     * <p>相对路径配合 Dify Web 的子路径构建（{@code NEXT_PUBLIC_BASE_PATH=/dify}）生效，
     * 静态资源同样经 {@code /dify/**} 代理，浏览器侧保持同源。
     */
    public String embedUrl() {
        return embedUrl(appId);
    }

    /** 生成指定 Dify 应用的画布地址，用于一条本地流程绑定一个独立 Dify App。 */
    public String embedUrl(String targetAppId) {
        if (!enabled || !notBlank(targetAppId)) {
            return "";
        }
        if (proxyEnabled) {
            return "/dify/app/" + targetAppId + "/workflow";
        }
        if (!notBlank(consoleBaseUrl)) {
            return "";
        }
        return stripTrailingSlash(consoleBaseUrl) + "/app/" + targetAppId + "/workflow";
    }

    /** 派生指定应用凭证的调用配置，其余地址、用户和超时沿用全局参数。 */
    public DifyConfig withAppCredential(String targetAppId, String targetApiKey) {
        return new DifyConfig(
                enabled, consoleBaseUrl, apiBaseUrl, targetAppId, targetApiKey, user, timeoutSeconds,
                proxyEnabled, proxyTarget, proxyStripPrefix, toolToken, toolTokenPrevious,
                toolWriteEnabled, toolOperator);
    }

    /** 代理转发目标：优先 dify.proxy.target，未填写时回落控制台地址；未开启代理返回空串。 */
    public String proxyRoot() {
        if (!proxyEnabled) {
            return "";
        }
        String target = notBlank(proxyTarget) ? proxyTarget : consoleBaseUrl;
        return notBlank(target) ? stripTrailingSlash(target) : "";
    }

    /** 工具接口是否可用：配置了令牌才能让 Dify 自定义工具回调本系统。 */
    public boolean toolEnabled() {
        return notBlank(toolToken);
    }

    /** 写回是否开放：默认关闭，需显式把 dify.tool.write.enabled 置为 true。 */
    public boolean writeEnabled() {
        return toolEnabled() && toolWriteEnabled;
    }

    /** 写回留痕的操作人名称，空值回落默认值。 */
    public String writeOperator() {
        return notBlank(toolOperator) ? toolOperator.trim() : DEFAULT_TOOL_OPERATOR;
    }

    /** 接口地址规整：去掉尾部斜杠，兼容填写 {@code http://host/v1/} 的写法。 */
    public String apiRoot() {
        if (!notBlank(apiBaseUrl)) {
            return "";
        }
        String base = stripTrailingSlash(apiBaseUrl);
        return base.endsWith("/v1") ? base : base + "/v1";
    }

    private static String stripTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
