package cn.com.css.system.service;

import cn.com.css.auth.LoginUser;
import cn.com.css.system.dto.LoginRequest;
import cn.com.css.system.dto.LoginResponse;

import jakarta.servlet.http.HttpServletRequest;

public interface AuthService {

    LoginResponse login(LoginRequest request, HttpServletRequest httpRequest);

    /**
     * 统一身份认证票据校验通过后的免密登录。
     */
    LoginResponse ssoLogin(String username, HttpServletRequest httpRequest);

    LoginResponse currentUser(LoginUser loginUser);

    void logout(LoginUser loginUser);

    void changePassword(Long userId, String oldPassword, String newPassword);
}
