package cn.com.css.open.service;

/**
 * 开放接口访问令牌（T11-13）：client_credentials 式签发短期令牌。
 *
 * <p>令牌复用平台 JWT 密钥，但独立标记 typ=open，且 subject 为 appKey、claim 内含绑定租户；
 * 平台用户令牌不含该标记，两条鉴权链路互不串用。
 */
public interface OpenTokenService {

    /** 令牌类型标记：与平台用户令牌区分。 */
    public static final String TOKEN_TYPE = "open";

    /** 签发结果：令牌与有效期（秒）。 */
    public record IssuedToken(String accessToken, long expiresIn) {
    }

    /** 令牌声明：调用方应用与绑定租户。 */
    public record OpenToken(String appKey, long tenantId) {
    }

    /** 令牌非法：统一按 401 返回，不区分具体原因以免泄露。 */
    public static class InvalidTokenException extends RuntimeException {
        public InvalidTokenException(String message) {
            super(message);
        }
    }

    /** 为开放应用签发访问令牌，有效期取参数配置。 */
    IssuedToken issue(String appKey, long tenantId);

    /**
     * 解析并校验访问令牌：签名、有效期、类型标记与租户声明缺一不可。
     *
     * @throws InvalidTokenException 令牌无效、过期或类型不符
     */
    OpenToken parse(String token);
}
