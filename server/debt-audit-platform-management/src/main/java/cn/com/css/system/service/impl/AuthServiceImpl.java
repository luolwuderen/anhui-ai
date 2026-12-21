package cn.com.css.system.service.impl;

import cn.com.css.auth.service.JwtService;
import cn.com.css.auth.LoginUser;
import cn.com.css.common.exception.BizException;
import cn.com.css.common.exception.ErrorCode;
import cn.com.css.common.tenant.TenantContext;
import cn.com.css.system.dto.LoginRequest;
import cn.com.css.system.dto.LoginResponse;
import cn.com.css.system.entity.SysDept;
import cn.com.css.system.entity.SysLoginLog;
import cn.com.css.system.entity.SysSecurityPolicy;
import cn.com.css.system.entity.SysUser;
import cn.com.css.system.mapper.SysDeptMapper;
import cn.com.css.system.mapper.SysLoginLogMapper;
import cn.com.css.system.mapper.SysMenuMapper;
import cn.com.css.system.mapper.SysRoleMapper;
import cn.com.css.system.mapper.SysUserMapper;
import cn.com.css.system.service.AuthService;
import cn.com.css.system.service.CaptchaService;
import cn.com.css.system.service.SecurityPolicyService;
import cn.com.css.system.service.SessionService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final SysUserMapper userMapper;
    private final SysDeptMapper deptMapper;
    private final SysRoleMapper roleMapper;
    private final SysMenuMapper menuMapper;
    private final SysLoginLogMapper loginLogMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final SecurityPolicyService securityPolicyService;
    private final CaptchaService captchaService;
    private final SessionService sessionService;

    @Override
    public LoginResponse login(LoginRequest request, HttpServletRequest httpRequest) {
        SysSecurityPolicy policy = securityPolicyService.current();
        if ("SSO_ONLY".equals(policy.getLoginMode())) {
            saveLoginLog(request.getUsername(), null, null, httpRequest, false,
                    "当前仅支持统一身份认证登录", "LOCAL", policy);
            throw new BizException("当前仅支持统一身份认证登录");
        }
        if (Integer.valueOf(1).equals(policy.getCaptchaEnabled())
                && !captchaService.validate(request.getCaptchaKey(), request.getCaptchaCode())) {
            saveLoginLog(request.getUsername(), null, null, httpRequest, false,
                    "验证码错误或已失效", "LOCAL", policy);
            throw new BizException("验证码错误或已失效，请刷新后重试");
        }
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, request.getUsername()));
        if (user == null) {
            saveLoginLog(request.getUsername(), null, null, httpRequest, false,
                    "账号或密码错误", "LOCAL", policy);
            throw new BizException(ErrorCode.LOGIN_FAILED);
        }
        String locked = securityPolicyService.lockedMessage(user.getId());
        if (locked != null) {
            saveLoginLog(user.getUsername(), user.getRealName(), deptName(user.getDeptId()),
                    httpRequest, false, locked, "LOCAL", policy);
            throw new BizException(locked);
        }
        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            int remaining = securityPolicyService.registerLoginFailure(user.getId(), policy);
            String reason = remaining == 0
                    ? "口令错误达到阈值，账号已锁定"
                    : "账号或密码错误，剩余尝试 " + remaining + " 次";
            saveLoginLog(user.getUsername(), user.getRealName(), deptName(user.getDeptId()),
                    httpRequest, false, reason, "LOCAL", policy);
            throw new BizException(reason);
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            saveLoginLog(user.getUsername(), user.getRealName(), deptName(user.getDeptId()),
                    httpRequest, false, "账号未启用或待授权", "LOCAL", policy);
            throw new BizException(ErrorCode.ACCOUNT_DISABLED);
        }
        securityPolicyService.registerLoginSuccess(user.getId());
        return buildLoginResponse(user, "LOCAL", policy, httpRequest);
    }

    @Override
    public LoginResponse ssoLogin(String username, HttpServletRequest httpRequest) {
        SysSecurityPolicy policy = securityPolicyService.current();
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username));
        if (user == null) {
            saveLoginLog(username, null, null, httpRequest, false,
                    "统一身份认证账号未建立映射", "SSO", policy);
            throw new BizException("统一身份认证账号未在本系统建立映射");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            saveLoginLog(username, user.getRealName(), deptName(user.getDeptId()),
                    httpRequest, false, "账号未启用或待授权", "SSO", policy);
            throw new BizException(ErrorCode.ACCOUNT_DISABLED);
        }
        securityPolicyService.registerLoginSuccess(user.getId());
        return buildLoginResponse(user, "SSO", policy, httpRequest);
    }

    @Override
    public LoginResponse currentUser(LoginUser loginUser) {
        LoginResponse response = new LoginResponse();
        // 角色与权限点均从库中重新读取，保证授权变更后前端可即时刷新
        response.setRoles(roleMapper.selectCodesByUserId(loginUser.getUserId()));
        response.setRoleNames(roleMapper.selectNamesByUserId(loginUser.getUserId()));
        response.setPerms(menuMapper.selectPermsByUserId(loginUser.getUserId()));
        response.setMustChangePassword(securityPolicyService.mustChangePassword(loginUser.getUserId()));
        response.setPasswordExpireDays(securityPolicyService.remainingPasswordDays(loginUser.getUserId()));
        response.setTenantId(loginUser.getTenantId() == null
                ? TenantContext.DEFAULT_TENANT_ID : loginUser.getTenantId());
        LoginResponse.UserInfo info = new LoginResponse.UserInfo();
        info.setId(loginUser.getUserId());
        info.setUsername(loginUser.getUsername());
        info.setRealName(loginUser.getRealName());
        info.setDeptId(loginUser.getDeptId());
        info.setDeptName(deptName(loginUser.getDeptId()));
        response.setUser(info);
        return response;
    }

    @Override
    public void logout(LoginUser loginUser) {
        if (loginUser != null && loginUser.getTokenId() != null) {
            sessionService.revoke(loginUser.getTokenId());
        }
    }

    @Override
    public void changePassword(Long userId, String oldPassword, String newPassword) {
        securityPolicyService.changePassword(userId, oldPassword, newPassword);
    }

    private LoginResponse buildLoginResponse(SysUser user, String loginType,
                                             SysSecurityPolicy policy, HttpServletRequest httpRequest) {
        List<String> roles = roleMapper.selectCodesByUserId(user.getId());
        List<String> perms = menuMapper.selectPermsByUserId(user.getId());
        LoginUser loginUser = new LoginUser(user.getId(), user.getUsername(), user.getRealName(),
                user.getDeptId(), roles, perms);
        loginUser.setTenantId(user.getTenantId() == null ? TenantContext.DEFAULT_TENANT_ID : user.getTenantId());
        String tokenId = UUID.randomUUID().toString().replace("-", "");
        String token = jwtService.generate(loginUser, policy.getSessionIdleMinutes(), tokenId);
        loginUser.setTokenId(tokenId);

        SysUser update = new SysUser();
        update.setId(user.getId());
        update.setLastLoginTime(LocalDateTime.now());
        userMapper.updateById(update);
        sessionService.open(user.getId(), tokenId, loginType, clientIp(httpRequest),
                policy.getConcurrentSessionLimit() == null ? 1 : policy.getConcurrentSessionLimit());
        saveLoginLog(user.getUsername(), user.getRealName(), deptName(user.getDeptId()),
                httpRequest, true, null, loginType, policy);

        LoginResponse response = new LoginResponse();
        response.setToken(token);
        response.setTenantId(loginUser.getTenantId());
        response.setRoles(roles);
        response.setRoleNames(roleMapper.selectNamesByUserId(user.getId()));
        response.setPerms(perms);
        response.setMustChangePassword(securityPolicyService.mustChangePassword(user.getId()));
        response.setPasswordExpireDays(securityPolicyService.remainingPasswordDays(user.getId()));
        LoginResponse.UserInfo info = new LoginResponse.UserInfo();
        info.setId(user.getId());
        info.setUsername(user.getUsername());
        info.setRealName(user.getRealName());
        info.setDeptId(user.getDeptId());
        info.setDeptName(deptName(user.getDeptId()));
        response.setUser(info);
        return response;
    }

    private String deptName(Long deptId) {
        if (deptId == null) {
            return null;
        }
        SysDept dept = deptMapper.selectById(deptId);
        return dept == null ? null : dept.getName();
    }

    private void saveLoginLog(String username, String realName, String deptName,
                              HttpServletRequest request, boolean success, String reason,
                              String loginType, SysSecurityPolicy policy) {
        if (success && "FAIL_ONLY".equals(policy.getLoginAuditScope())) {
            return;
        }
        SysLoginLog entity = new SysLoginLog();
        entity.setUsername(username);
        entity.setRealName(realName);
        entity.setDeptName(deptName);
        entity.setIp(clientIp(request));
        entity.setClient(request.getHeader("User-Agent"));
        entity.setLoginType(loginType);
        entity.setSuccess(success ? 1 : 0);
        entity.setFailReason(reason);
        entity.setCreateTime(LocalDateTime.now());
        loginLogMapper.insert(entity);
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
