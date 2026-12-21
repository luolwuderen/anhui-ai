package cn.com.css.system.controller;

import cn.com.css.common.api.Result;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.dto.LoginResponse;
import cn.com.css.system.dto.SsoAuthorizeVO;
import cn.com.css.system.dto.SsoTicketRequest;
import cn.com.css.system.dto.SsoTicketVO;
import cn.com.css.system.service.AuthService;
import cn.com.css.system.service.SsoService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/sso")
@RequiredArgsConstructor
public class SsoController {

    private final SsoService ssoService;
    private final AuthService authService;

    @GetMapping("/authorize")
    public Result<SsoAuthorizeVO> authorize() {
        return Result.ok(ssoService.authorize());
    }

    /**
     * 演示模式签发票据，仅用于本地联调；生产环境 sso.mode 配置为 REDIRECT 后该接口不可用。
     */
    @PostMapping("/mock-ticket")
    public Result<SsoTicketVO> mockTicket(@Valid @RequestBody SsoTicketRequest request) {
        if (!ssoService.mockEnabled()) {
            throw new BizException("统一身份认证演示模式未开启");
        }
        return Result.ok(ssoService.issueMockTicket(request.getUsername()));
    }

    @GetMapping("/callback")
    public Result<LoginResponse> callback(@RequestParam String ticket, HttpServletRequest httpRequest) {
        String username = ssoService.exchange(ticket);
        return Result.ok(authService.ssoLogin(username, httpRequest));
    }

    /**
     * OAuth2 / OIDC 授权码模式回调：以 code + state 换取统一身份账号后免密登录。
     */
    @GetMapping("/oauth2/callback")
    public Result<LoginResponse> oauth2Callback(@RequestParam String code,
                                                @RequestParam(required = false) String state,
                                                HttpServletRequest httpRequest) {
        String username = ssoService.exchangeOAuth2(code, state);
        return Result.ok(authService.ssoLogin(username, httpRequest));
    }
}
