package cn.com.css.system.audit.annotation;

import cn.com.css.auth.SessionGuard;
import cn.com.css.system.entity.SysSecurityPolicy;
import cn.com.css.system.entity.SysUserSession;
import cn.com.css.system.service.SecurityPolicyService;
import cn.com.css.system.service.SessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 会话守卫实现：令牌被挤出、会话空闲超时或首次登录未改密时拦截请求。
 */
@Component
@RequiredArgsConstructor
public class DbSessionGuard implements SessionGuard {

    private final SessionService sessionService;
    private final SecurityPolicyService securityPolicyService;

    @Override
    public GuardResult check(Long userId, String tokenId) {
        SysUserSession session = sessionService.findByJti(tokenId);
        if (session == null || !Integer.valueOf(1).equals(session.getStatus())
                || !userId.equals(session.getUserId())) {
            return GuardResult.unauthorized("登录已失效，请重新登录");
        }
        SysSecurityPolicy policy = securityPolicyService.current();
        int idleMinutes = policy.getSessionIdleMinutes() == null ? 30 : policy.getSessionIdleMinutes();
        if (session.getLastActiveTime() != null
                && session.getLastActiveTime().plusMinutes(idleMinutes).isBefore(LocalDateTime.now())) {
            sessionService.revoke(tokenId);
            return GuardResult.unauthorized("会话空闲超时，请重新登录");
        }
        sessionService.touch(session);
        if (securityPolicyService.mustChangePassword(userId)) {
            return GuardResult.passwordChangeRequired("请先修改初始口令或已过期口令");
        }
        return GuardResult.ok();
    }
}
