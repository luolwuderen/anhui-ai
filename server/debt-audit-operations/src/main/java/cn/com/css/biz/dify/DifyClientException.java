package cn.com.css.biz.dify;

/**
 * Dify 调用失败：区分「未配置」「网络不可达」「非 2xx」「响应不可解析」，
 * 便于前端提示具体原因，不吞异常伪造成功。
 */
public class DifyClientException extends RuntimeException {

    private final int statusCode;

    public DifyClientException(String message) {
        this(message, 0, null);
    }

    public DifyClientException(String message, Throwable cause) {
        this(message, 0, cause);
    }

    public DifyClientException(String message, int statusCode, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
    }

    public int getStatusCode() {
        return statusCode;
    }
}
