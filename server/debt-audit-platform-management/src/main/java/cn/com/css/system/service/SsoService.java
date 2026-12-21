package cn.com.css.system.service;

import cn.com.css.system.dto.SsoAuthorizeVO;
import cn.com.css.system.dto.SsoTicketVO;

/**
 * 统一身份认证：票据免密登录。REDIRECT 为生产模式，回跳票据由省平台校验接口换取账号；
 * MOCK 模式用于本地演示，票据采用 SM4 加密载荷、SM3-HMAC 签名，一次性使用并在有效期后失效。
 */
public interface SsoService {

    SsoAuthorizeVO authorize();

    boolean mockEnabled();

    boolean oauth2Enabled();

    SsoTicketVO issueMockTicket(String username);

    String exchange(String ticket);

    /**
     * OAuth2 授权码模式：校验 state 防 CSRF 与重放，换取令牌后取统一身份账号。
     */
    String exchangeOAuth2(String code, String state);
}
