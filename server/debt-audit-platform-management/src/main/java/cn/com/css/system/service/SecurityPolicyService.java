package cn.com.css.system.service;

import cn.com.css.system.dto.SaveSecurityPolicyRequest;
import cn.com.css.system.entity.SysSecurityPolicy;
import cn.com.css.system.entity.SysUserSecurity;

import java.util.List;

/**
 * 安全策略：口令、登录锁定、会话与登录方式；策略版本化保存并保留历史。
 */
public interface SecurityPolicyService {

    SysSecurityPolicy current();

    List<SysSecurityPolicy> versions();

    SysSecurityPolicy save(SaveSecurityPolicyRequest request, String operator);

    SysSecurityPolicy restore(Integer version, String operator);

    String validatePassword(String password, SysSecurityPolicy policy);

    void changePassword(Long userId, String oldPassword, String newPassword);

    /**
     * 管理员重置口令或新建账号后调用：按策略要求下次登录强制改密。
     */
    void markPasswordChangedByAdmin(Long userId, String encodedPassword);

    /**
     * 用户安全状态快照：失败次数、锁定截止、口令更新时间与强制改密标记。
     */
    cn.com.css.system.dto.UserSecurityVO snapshot(Long userId);

    /**
     * 管理员强制账号下次登录修改口令，不重置现有口令。
     */
    void requirePasswordChange(Long userId);

    boolean mustChangePassword(Long userId);

    long remainingPasswordDays(Long userId);

    String lockedMessage(Long userId);

    /**
     * 记录一次登录失败；返回剩余可尝试次数，返回 0 表示本次已触发锁定。
     */
    int registerLoginFailure(Long userId, SysSecurityPolicy policy);

    void registerLoginSuccess(Long userId);

    /**
     * 管理员人工解锁，必须填写解锁原因并写入审计日志。
     */
    void unlock(Long userId, String reason, String operator);

    SysUserSecurity ensureRow(Long userId);
}
