package cn.com.css.biz.ai.exception;

/**
 * 模型通道异常：code 用于降级/配额判断，retryable 表示可切换备用模型重试。
 */
public class AiModelException extends RuntimeException {

    public static final String RATE_LIMITED = "RATE_LIMITED";
    public static final String QUOTA_EXHAUSTED = "QUOTA_EXHAUSTED";
    public static final String TIMEOUT = "TIMEOUT";
    public static final String UNAVAILABLE = "UNAVAILABLE";
    public static final String BAD_RESPONSE = "BAD_RESPONSE";
    public static final String UNAUTHORIZED = "UNAUTHORIZED";

    private final String code;
    private final boolean retryable;
    private final Integer retryAfterSeconds;

    public AiModelException(String code, String message, boolean retryable, Integer retryAfterSeconds) {
        super(message);
        this.code = code;
        this.retryable = retryable;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public String code() {
        return code;
    }

    public boolean isRetryable() {
        return retryable;
    }

    public Integer retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
