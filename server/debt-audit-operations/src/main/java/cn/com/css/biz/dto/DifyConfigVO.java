package cn.com.css.biz.dto;

import lombok.Data;

/**
 * Dify 编排配置视图：前端据此决定嵌入地址与降级提示，密钥只回传是否已配置。
 */
@Data
public class DifyConfigVO {

    private boolean enabled;
    private String consoleBaseUrl;
    private String apiBaseUrl;
    private String appId;
    private boolean apiKeyConfigured;
    private String user;
    private int timeoutSeconds;
    /** 嵌入 Dify 编排页的地址，未启用或未配置时为空。 */
    private String embedUrl;
    /** 是否可以直接嵌入与运行。 */
    private boolean ready;
    /** 是否开启同源反向代理（浏览器经本站 /dify/** 访问 Dify）。 */
    private boolean proxyEnabled;
    /** 代理转发目标地址，未填写时回落控制台地址。 */
    private String proxyTarget;
    /** 代理是否去掉 /dify 前缀后转发。 */
    private boolean proxyStripPrefix;
    /** 工具接口令牌是否已配置（令牌本身不回传）。 */
    private boolean toolTokenConfigured;
    private String notice;
}
