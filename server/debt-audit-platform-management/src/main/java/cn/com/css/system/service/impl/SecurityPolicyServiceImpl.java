package cn.com.css.system.service.impl;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.dto.SaveSecurityPolicyRequest;
import cn.com.css.system.entity.SysPasswordHistory;
import cn.com.css.system.entity.SysSecurityPolicy;
import cn.com.css.system.entity.SysUser;
import cn.com.css.system.entity.SysUserSecurity;
import cn.com.css.system.mapper.SysPasswordHistoryMapper;
import cn.com.css.system.mapper.SysSecurityPolicyMapper;
import cn.com.css.system.mapper.SysUserMapper;
import cn.com.css.system.mapper.SysUserSecurityMapper;
import cn.com.css.system.service.SecurityPolicyService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * {@link SecurityPolicyService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class SecurityPolicyServiceImpl implements SecurityPolicyService {

    private static final int HISTORY_KEEP = 5;

    private final SysSecurityPolicyMapper policyMapper;
    private final SysUserSecurityMapper userSecurityMapper;
    private final SysPasswordHistoryMapper passwordHistoryMapper;
    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    @Override
    public SysSecurityPolicy current() {
        SysSecurityPolicy policy = policyMapper.selectOne(new LambdaQueryWrapper<SysSecurityPolicy>()
                .eq(SysSecurityPolicy::getCurrentFlag, 1)
                .orderByDesc(SysSecurityPolicy::getVersion)
                .last("limit 1"));
        return policy == null ? defaults() : policy;
    }

    @Override
    public List<SysSecurityPolicy> versions() {
        return policyMapper.selectList(new LambdaQueryWrapper<SysSecurityPolicy>()
                .orderByDesc(SysSecurityPolicy::getVersion));
    }

    @Transactional
    @Override
    public SysSecurityPolicy save(SaveSecurityPolicyRequest request, String operator) {
        SysSecurityPolicy before = current();
        SysSecurityPolicy entity = new SysSecurityPolicy();
        entity.setVersion(before.getVersion() == null ? 1 : before.getVersion() + 1);
        entity.setPasswordMinLength(request.getPasswordMinLength());
        entity.setPasswordComplexity(request.getPasswordComplexity());
        entity.setPasswordExpireDays(request.getPasswordExpireDays());
        entity.setPasswordHistoryCount(request.getPasswordHistoryCount());
        entity.setForceChangeFirstLogin(request.getForceChangeFirstLogin());
        entity.setLoginFailThreshold(request.getLoginFailThreshold());
        entity.setLockMinutes(request.getLockMinutes());
        entity.setFailResetMinutes(request.getFailResetMinutes());
        entity.setUnlockReasonRequired(request.getUnlockReasonRequired());
        entity.setCaptchaEnabled(request.getCaptchaEnabled());
        entity.setSessionIdleMinutes(request.getSessionIdleMinutes());
        entity.setConcurrentSessionLimit(request.getConcurrentSessionLimit());
        entity.setLoginMode(request.getLoginMode());
        entity.setLoginAuditScope(request.getLoginAuditScope());
        entity.setCurrentFlag(1);
        entity.setOperator(operator);
        entity.setChangeReason(request.getChangeReason() == null || request.getChangeReason().isBlank()
                ? "策略变更" : request.getChangeReason());
        entity.setCreateTime(LocalDateTime.now());
        policyMapper.insert(entity);
        policyMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<SysSecurityPolicy>()
                .ne("id", entity.getId())
                .set("current_flag", 0));
        auditService.record("安全策略", "保存策略", "sys_security_policy#V" + entity.getVersion(),
                "SUCCESS", "变更前[" + summary(before) + "] 变更后[" + summary(entity) + "]");
        return entity;
    }

    @Transactional
    @Override
    public SysSecurityPolicy restore(Integer version, String operator) {
        SysSecurityPolicy history = policyMapper.selectOne(new LambdaQueryWrapper<SysSecurityPolicy>()
                .eq(SysSecurityPolicy::getVersion, version)
                .last("limit 1"));
        if (history == null) {
            throw new BizException("历史版本不存在");
        }
        SaveSecurityPolicyRequest request = new SaveSecurityPolicyRequest();
        request.setPasswordMinLength(history.getPasswordMinLength());
        request.setPasswordComplexity(history.getPasswordComplexity());
        request.setPasswordExpireDays(history.getPasswordExpireDays());
        request.setPasswordHistoryCount(history.getPasswordHistoryCount());
        request.setForceChangeFirstLogin(history.getForceChangeFirstLogin());
        request.setLoginFailThreshold(history.getLoginFailThreshold());
        request.setLockMinutes(history.getLockMinutes());
        request.setFailResetMinutes(history.getFailResetMinutes());
        request.setUnlockReasonRequired(history.getUnlockReasonRequired());
        request.setCaptchaEnabled(history.getCaptchaEnabled());
        request.setSessionIdleMinutes(history.getSessionIdleMinutes());
        request.setConcurrentSessionLimit(history.getConcurrentSessionLimit());
        request.setLoginMode(history.getLoginMode());
        request.setLoginAuditScope(history.getLoginAuditScope());
        request.setChangeReason("恢复历史版本 V" + version);
        SysSecurityPolicy restored = save(request, operator);
        auditService.record("安全策略", "恢复历史版本", "sys_security_policy#V" + version,
                "SUCCESS", "恢复为 V" + version + "，生成新版本 V" + restored.getVersion());
        return restored;
    }

    @Override
    public String validatePassword(String password, SysSecurityPolicy policy) {
        if (password == null || password.isBlank()) {
            return "新口令不能为空";
        }
        int minLength = policy.getPasswordMinLength() == null ? 8 : policy.getPasswordMinLength();
        if (password.length() < minLength) {
            return "口令长度不能少于 " + minLength + " 位";
        }
        String complexity = policy.getPasswordComplexity() == null ? "THREE_OF_FOUR" : policy.getPasswordComplexity();
        int classes = 0;
        if (password.chars().anyMatch(Character::isLowerCase)) {
            classes++;
        }
        if (password.chars().anyMatch(Character::isUpperCase)) {
            classes++;
        }
        if (password.chars().anyMatch(Character::isDigit)) {
            classes++;
        }
        if (password.chars().anyMatch(ch -> !Character.isLetterOrDigit(ch))) {
            classes++;
        }
        if ("THREE_OF_FOUR".equals(complexity) && classes < 3) {
            return "口令须包含大写字母、小写字母、数字、特殊字符中的至少三类";
        }
        if ("ALL_FOUR".equals(complexity) && classes < 4) {
            return "口令须同时包含大写字母、小写字母、数字与特殊字符";
        }
        return null;
    }

    @Transactional
    @Override
    public void changePassword(Long userId, String oldPassword, String newPassword) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException("用户不存在");
        }
        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new BizException("原口令不正确");
        }
        SysSecurityPolicy policy = current();
        String error = validatePassword(newPassword, policy);
        if (error != null) {
            throw new BizException(error);
        }
        if (passwordEncoder.matches(newPassword, user.getPassword())) {
            throw new BizException("新口令不能与原口令相同");
        }
        int historyCount = policy.getPasswordHistoryCount() == null ? 0 : policy.getPasswordHistoryCount();
        if (historyCount > 0) {
            List<SysPasswordHistory> history = passwordHistoryMapper.selectList(
                    new LambdaQueryWrapper<SysPasswordHistory>()
                            .eq(SysPasswordHistory::getUserId, userId)
                            .orderByDesc(SysPasswordHistory::getId)
                            .last("limit " + historyCount));
            if (history.stream().anyMatch(item -> passwordEncoder.matches(newPassword, item.getPasswordHash()))) {
                throw new BizException("新口令不能与最近 " + historyCount + " 次使用过的口令重复");
            }
        }
        String encoded = passwordEncoder.encode(newPassword);
        SysUser update = new SysUser();
        update.setId(userId);
        update.setPassword(encoded);
        update.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(update);
        appendHistory(userId, encoded);
        SysUserSecurity security = ensureRow(userId);
        security.setPasswordUpdateTime(LocalDateTime.now());
        security.setMustChangePassword(0);
        security.setUpdateTime(LocalDateTime.now());
        userSecurityMapper.updateById(security);
        auditService.record("认证与会话", "修改口令", "sys_user#" + userId, "SUCCESS", "用户自助修改登录口令");
    }

    @Transactional
    @Override
    public void markPasswordChangedByAdmin(Long userId, String encodedPassword) {
        ensureRow(userId);
        userSecurityMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<SysUserSecurity>()
                        .eq("user_id", userId)
                        .set("password_update_time", LocalDateTime.now())
                        .set("must_change_password", 1)
                        .set("fail_count", 0)
                        .set("lock_until", null));
        appendHistory(userId, encodedPassword);
    }

    @Override
    public cn.com.css.system.dto.UserSecurityVO snapshot(Long userId) {
        SysUserSecurity security = userSecurityMapper.selectById(userId);
        cn.com.css.system.dto.UserSecurityVO vo = new cn.com.css.system.dto.UserSecurityVO();
        if (security == null) {
            vo.setFailCount(0);
            vo.setMustChangePassword(0);
            return vo;
        }
        vo.setFailCount(security.getFailCount());
        vo.setLockUntil(security.getLockUntil());
        vo.setPasswordUpdateTime(security.getPasswordUpdateTime());
        vo.setMustChangePassword(security.getMustChangePassword());
        return vo;
    }

    @Override
    public void requirePasswordChange(Long userId) {
        ensureRow(userId);
        userSecurityMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<SysUserSecurity>()
                        .eq("user_id", userId)
                        .set("must_change_password", 1));
    }

    @Override
    public boolean mustChangePassword(Long userId) {        SysSecurityPolicy policy = current();
        SysUserSecurity security = userSecurityMapper.selectById(userId);
        if (security == null) {
            return false;
        }
        if (Integer.valueOf(1).equals(security.getMustChangePassword())
                && Integer.valueOf(1).equals(policy.getForceChangeFirstLogin())) {
            return true;
        }
        return isPasswordExpired(security, policy);
    }

    @Override
    public long remainingPasswordDays(Long userId) {
        SysSecurityPolicy policy = current();
        SysUserSecurity security = userSecurityMapper.selectById(userId);
        if (security == null || policy.getPasswordExpireDays() == null || policy.getPasswordExpireDays() <= 0) {
            return -1;
        }
        LocalDateTime base = security.getPasswordUpdateTime();
        if (base == null) {
            return -1;
        }
        long days = ChronoUnit.DAYS.between(LocalDateTime.now(), base.plusDays(policy.getPasswordExpireDays()));
        return Math.max(days, 0);
    }

    @Override
    public String lockedMessage(Long userId) {
        SysUserSecurity security = userSecurityMapper.selectById(userId);
        if (security == null || security.getLockUntil() == null) {
            return null;
        }
        LocalDateTime now = LocalDateTime.now();
        if (security.getLockUntil().isAfter(now)) {
            long minutes = Duration.between(now, security.getLockUntil()).toMinutes() + 1;
            return "账号已锁定，请 " + minutes + " 分钟后重试或联系安全管理员解锁";
        }
        SysUserSecurity update = new SysUserSecurity();
        update.setUserId(userId);
        update.setFailCount(0);
        update.setUpdateTime(now);
        userSecurityMapper.updateById(update);
        userSecurityMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<SysUserSecurity>()
                        .eq("user_id", userId)
                        .set("lock_until", null));
        return null;
    }

    @Transactional
    @Override
    public int registerLoginFailure(Long userId, SysSecurityPolicy policy) {
        SysUserSecurity security = ensureRow(userId);
        LocalDateTime now = LocalDateTime.now();
        int failCount = security.getFailCount() == null ? 0 : security.getFailCount();
        if (security.getLastFailTime() == null
                || security.getLastFailTime().plusMinutes(policy.getFailResetMinutes() == null
                ? 1440 : policy.getFailResetMinutes()).isBefore(now)) {
            failCount = 0;
        }
        failCount++;
        int threshold = policy.getLoginFailThreshold() == null ? 5 : policy.getLoginFailThreshold();
        SysUserSecurity update = new SysUserSecurity();
        update.setUserId(userId);
        update.setFailCount(failCount);
        update.setLastFailTime(now);
        update.setUpdateTime(now);
        if (failCount >= threshold) {
            update.setLockUntil(now.plusMinutes(policy.getLockMinutes() == null ? 30 : policy.getLockMinutes()));
            update.setFailCount(0);
        }
        userSecurityMapper.updateById(update);
        return failCount >= threshold ? 0 : threshold - failCount;
    }

    @Override
    public void registerLoginSuccess(Long userId) {
        SysUserSecurity update = new SysUserSecurity();
        update.setUserId(userId);
        update.setFailCount(0);
        update.setUpdateTime(LocalDateTime.now());
        userSecurityMapper.updateById(update);
        userSecurityMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<SysUserSecurity>()
                        .eq("user_id", userId)
                        .set("lock_until", null));
    }

    @Override
    public void unlock(Long userId, String reason, String operator) {
        if (reason == null || reason.isBlank()) {
            throw new BizException("请填写解锁原因");
        }
        SysUserSecurity security = userSecurityMapper.selectById(userId);
        if (security == null) {
            throw new BizException("账号不存在或无需解锁");
        }
        userSecurityMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<SysUserSecurity>()
                        .eq("user_id", userId)
                        .set("fail_count", 0)
                        .set("lock_until", null));
        auditService.record("用户管理", "账号解锁", "sys_user#" + userId, "SUCCESS",
                "解锁原因：" + reason + "；操作人：" + operator);
    }

    @Override
    public SysUserSecurity ensureRow(Long userId) {
        SysUserSecurity security = userSecurityMapper.selectById(userId);
        if (security != null) {
            return security;
        }
        security = new SysUserSecurity();
        security.setUserId(userId);
        security.setFailCount(0);
        security.setPasswordUpdateTime(LocalDateTime.now());
        security.setMustChangePassword(0);
        security.setUpdateTime(LocalDateTime.now());
        userSecurityMapper.insert(security);
        return security;
    }

    private boolean isPasswordExpired(SysUserSecurity security, SysSecurityPolicy policy) {
        if (policy.getPasswordExpireDays() == null || policy.getPasswordExpireDays() <= 0) {
            return false;
        }
        return security.getPasswordUpdateTime() != null
                && security.getPasswordUpdateTime().plusDays(policy.getPasswordExpireDays())
                .isBefore(LocalDateTime.now());
    }

    private void appendHistory(Long userId, String encodedPassword) {
        SysPasswordHistory history = new SysPasswordHistory();
        history.setUserId(userId);
        history.setPasswordHash(encodedPassword);
        history.setCreateTime(LocalDateTime.now());
        passwordHistoryMapper.insert(history);
        List<SysPasswordHistory> rows = passwordHistoryMapper.selectList(
                new LambdaQueryWrapper<SysPasswordHistory>()
                        .eq(SysPasswordHistory::getUserId, userId)
                        .orderByDesc(SysPasswordHistory::getId));
        for (int i = HISTORY_KEEP; i < rows.size(); i++) {
            passwordHistoryMapper.deleteById(rows.get(i).getId());
        }
    }

    private SysSecurityPolicy defaults() {
        SysSecurityPolicy policy = new SysSecurityPolicy();
        policy.setVersion(0);
        policy.setPasswordMinLength(8);
        policy.setPasswordComplexity("THREE_OF_FOUR");
        policy.setPasswordExpireDays(90);
        policy.setPasswordHistoryCount(2);
        policy.setForceChangeFirstLogin(1);
        policy.setLoginFailThreshold(5);
        policy.setLockMinutes(30);
        policy.setFailResetMinutes(1440);
        policy.setUnlockReasonRequired(1);
        policy.setCaptchaEnabled(1);
        policy.setSessionIdleMinutes(30);
        policy.setConcurrentSessionLimit(1);
        policy.setLoginMode("SSO_AND_LOCAL");
        policy.setLoginAuditScope("ALL");
        policy.setCurrentFlag(1);
        return policy;
    }

    private String summary(SysSecurityPolicy policy) {
        if (policy == null) {
            return "";
        }
        return "口令长度=" + policy.getPasswordMinLength()
                + ";复杂度=" + policy.getPasswordComplexity()
                + ";有效期=" + policy.getPasswordExpireDays() + "天"
                + ";失败阈值=" + policy.getLoginFailThreshold()
                + ";锁定时长=" + policy.getLockMinutes() + "分钟"
                + ";空闲超时=" + policy.getSessionIdleMinutes() + "分钟"
                + ";并发会话=" + policy.getConcurrentSessionLimit()
                + ";登录方式=" + policy.getLoginMode()
                + ";验证码=" + policy.getCaptchaEnabled();
    }
}
