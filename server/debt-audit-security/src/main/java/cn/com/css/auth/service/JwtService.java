package cn.com.css.auth.service;

import cn.com.css.auth.LoginUser;

/**
 * 令牌服务：签发与解析登录令牌，有效期随安全策略实时变化。
 */
public interface JwtService {

    String generate(LoginUser user);

    /**
     * 按安全策略中的会话空闲超时生成令牌，有效期随策略实时变化。
     */
    String generate(LoginUser user, int expireMinutes);

    String generate(LoginUser user, int expireMinutes, String tokenId);

    LoginUser parse(String token);
}
