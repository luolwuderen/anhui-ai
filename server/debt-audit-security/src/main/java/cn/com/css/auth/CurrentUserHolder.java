package cn.com.css.auth;

import cn.com.css.common.exception.BizException;
import cn.com.css.common.exception.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class CurrentUserHolder {

    private CurrentUserHolder() {
    }

    public static LoginUser get() {
        LoginUser user = getOrNull();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return user;
    }

    /**
     * 取当前登录用户，未认证（如登录接口内部查询）时返回 null，不抛异常。
     */
    public static LoginUser getOrNull() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof LoginUser user)) {
            return null;
        }
        return user;
    }
}
