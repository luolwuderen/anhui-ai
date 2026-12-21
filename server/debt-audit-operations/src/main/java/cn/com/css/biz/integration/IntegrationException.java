package cn.com.css.biz.integration;

/**
 * 对接调用异常：按可重试性分类，由编排层决定是否重试与如何记录批次。
 */
public class IntegrationException extends RuntimeException {

    /** 未启用或缺少地址 / 凭据 */
    public static final String NOT_CONFIGURED = "NOT_CONFIGURED";
    /** 连接或读取超时 */
    public static final String TIMEOUT = "TIMEOUT";
    /** 鉴权失败，不重试 */
    public static final String AUTH_FAILED = "AUTH_FAILED";
    /** 上游限流，可重试并尊重 Retry-After */
    public static final String RATE_LIMITED = "RATE_LIMITED";
    /** 上游 5xx 或网络错误，可重试 */
    public static final String REMOTE_ERROR = "REMOTE_ERROR";
    /** 响应结构或业务码不符合约定 */
    public static final String INVALID_RESPONSE = "INVALID_RESPONSE";

    private final String code;
    private final boolean retryable;
    private final Integer retryAfterSeconds;
    private final String requestId;

    public IntegrationException(String code, String message, boolean retryable,
                                Integer retryAfterSeconds, String requestId) {
        super(message);
        this.code = code;
        this.retryable = retryable;
        this.retryAfterSeconds = retryAfterSeconds;
        this.requestId = requestId;
    }

    public String code() {
        return code;
    }

    public boolean retryable() {
        return retryable;
    }

    public Integer retryAfterSeconds() {
        return retryAfterSeconds;
    }

    public String requestId() {
        return requestId;
    }
}
