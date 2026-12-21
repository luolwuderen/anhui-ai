package cn.com.css.biz.integration;

/**
 * 生效的对接配置：数据库值优先，缺失项由 yml 补足；密钥已解密。
 */
public record IntegrationConfig(String baseUrl, String authType, String appKey, String appSecret,
                                int timeoutMs, int batchSize, boolean enabled) {

    public static final String AUTH_HMAC = "HMAC";
    public static final String AUTH_BEARER = "BEARER";
    public static final String AUTH_NONE = "NONE";

    public boolean hmac() {
        return AUTH_HMAC.equalsIgnoreCase(authType);
    }

    public boolean bearer() {
        return AUTH_BEARER.equalsIgnoreCase(authType);
    }

    /** 启用且地址与必要凭据齐备时才允许外呼。 */
    public boolean usable() {
        if (!enabled || baseUrl == null || baseUrl.isBlank()) {
            return false;
        }
        if (AUTH_NONE.equalsIgnoreCase(authType)) {
            return true;
        }
        return appSecret != null && !appSecret.isBlank();
    }
}
