package cn.com.css.system.controller;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import cn.com.css.system.dto.CaptchaVO;
import cn.com.css.system.dto.ChangePasswordRequest;
import cn.com.css.system.dto.LoginConfigVO;
import cn.com.css.system.dto.LoginRequest;
import cn.com.css.system.dto.LoginResponse;
import cn.com.css.system.dto.MenuNode;
import cn.com.css.system.entity.SysSecurityPolicy;
import cn.com.css.system.service.AuthService;
import cn.com.css.system.service.CaptchaService;
import cn.com.css.system.service.MenuService;
import cn.com.css.system.service.SecurityPolicyService;
import cn.com.css.system.service.SsoService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final MenuService menuService;
    private final SecurityPolicyService securityPolicyService;
    private final CaptchaService captchaService;
    private final SsoService ssoService;

    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest request,
                                       HttpServletRequest httpRequest) {
        return Result.ok(authService.login(request, httpRequest));
    }

    @GetMapping("/login-config")
    public Result<LoginConfigVO> loginConfig() {
        SysSecurityPolicy policy = securityPolicyService.current();
        LoginConfigVO vo = new LoginConfigVO();
        vo.setCaptchaEnabled(Integer.valueOf(1).equals(policy.getCaptchaEnabled()));
        vo.setLoginMode(policy.getLoginMode());
        vo.setSsoEnabled(true);
        vo.setSsoMock(ssoService.mockEnabled());
        vo.setPasswordMinLength(policy.getPasswordMinLength() == null ? 8 : policy.getPasswordMinLength());
        vo.setPasswordComplexity(policy.getPasswordComplexity());
        return Result.ok(vo);
    }

    @GetMapping("/captcha")
    public Result<CaptchaVO> captcha() {
        return Result.ok(captchaService.generate());
    }

    @GetMapping("/me")
    public Result<LoginResponse> me() {
        return Result.ok(authService.currentUser(CurrentUserHolder.get()));
    }

    @GetMapping("/menus")
    public Result<List<MenuNode>> menus() {
        return Result.ok(menuService.treeByUser(CurrentUserHolder.get().getUserId()));
    }

    @PostMapping("/password")
    @AuditLog(module = "认证与会话", action = "修改口令")
    public Result<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(CurrentUserHolder.get().getUserId(),
                request.getOldPassword(), request.getNewPassword());
        return Result.ok();
    }

    @PostMapping("/logout")
    public Result<Void> logout() {
        authService.logout(CurrentUserHolder.getOrNull());
        return Result.ok();
    }
}
