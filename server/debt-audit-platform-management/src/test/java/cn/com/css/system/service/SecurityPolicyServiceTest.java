package cn.com.css.system.service;

import cn.com.css.system.audit.AuditService;
import cn.com.css.system.dto.SaveSecurityPolicyRequest;
import cn.com.css.system.entity.SysSecurityPolicy;
import cn.com.css.system.entity.SysUserSecurity;
import cn.com.css.system.mapper.SysPasswordHistoryMapper;
import cn.com.css.system.mapper.SysSecurityPolicyMapper;
import cn.com.css.system.mapper.SysUserMapper;
import cn.com.css.system.mapper.SysUserSecurityMapper;
import cn.com.css.system.service.impl.SecurityPolicyServiceImpl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;

@ExtendWith(MockitoExtension.class)
class SecurityPolicyServiceTest {

    @Mock
    private SysSecurityPolicyMapper policyMapper;
    @Mock
    private SysUserSecurityMapper userSecurityMapper;
    @Mock
    private SysPasswordHistoryMapper passwordHistoryMapper;
    @Mock
    private SysUserMapper userMapper;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuditService auditService;

    private SecurityPolicyService service;

    @BeforeEach
    void setUp() {
        service = new SecurityPolicyServiceImpl(policyMapper, userSecurityMapper, passwordHistoryMapper,
                userMapper, passwordEncoder, auditService);
    }

    @Test
    @DisplayName("保存安全策略时版本号递增并记录审计")
    void shouldIncreaseVersionWhenSaved() {
        when(policyMapper.selectOne(any())).thenReturn(policy(1, 5, 30));
        service.save(request(), "secadmin");

        ArgumentCaptor<SysSecurityPolicy> captor = ArgumentCaptor.forClass(SysSecurityPolicy.class);
        verify(policyMapper).insert(captor.capture());
        assertThat(captor.getValue().getVersion()).isEqualTo(2);
        assertThat(captor.getValue().getCurrentFlag()).isEqualTo(1);
        verify(auditService).record(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("口令复杂度按四类取三类校验")
    void shouldValidateComplexity() {
        SysSecurityPolicy policy = policy(1, 5, 30);
        policy.setPasswordMinLength(8);
        policy.setPasswordComplexity("THREE_OF_FOUR");
        assertThat(service.validatePassword("Admin123", policy)).isNull();
        assertThat(service.validatePassword("admin123", policy)).contains("至少三类");
        assertThat(service.validatePassword("Ad1@", policy)).contains("长度");
    }

    @Test
    @DisplayName("连续失败达到阈值后锁定账号")
    void shouldLockAccountWhenThresholdReached() {
        SysSecurityPolicy policy = policy(1, 5, 30);
        SysUserSecurity security = new SysUserSecurity();
        security.setUserId(9L);
        security.setFailCount(4);
        security.setLastFailTime(LocalDateTime.now());
        when(userSecurityMapper.selectById(9L)).thenReturn(security);

        int remaining = service.registerLoginFailure(9L, policy);

        assertThat(remaining).isZero();
        ArgumentCaptor<SysUserSecurity> captor = ArgumentCaptor.forClass(SysUserSecurity.class);
        verify(userSecurityMapper).updateById(captor.capture());
        assertThat(captor.getValue().getLockUntil()).isAfter(LocalDateTime.now());
    }

    @Test
    @DisplayName("口令超过有效期需强制修改")
    void shouldRequireChangeWhenPasswordExpired() {
        SysSecurityPolicy policy = policy(1, 5, 30);
        when(policyMapper.selectOne(any())).thenReturn(policy);
        SysUserSecurity security = new SysUserSecurity();
        security.setUserId(9L);
        security.setMustChangePassword(0);
        security.setPasswordUpdateTime(LocalDateTime.now().minusDays(60));
        when(userSecurityMapper.selectById(9L)).thenReturn(security);

        assertThat(service.mustChangePassword(9L)).isTrue();
    }

    @Test
    @DisplayName("锁定期内登录返回剩余等待时间提示")
    void shouldReturnLockedMessage() {
        SysUserSecurity security = new SysUserSecurity();
        security.setUserId(9L);
        security.setLockUntil(LocalDateTime.now().plusMinutes(10));
        when(userSecurityMapper.selectById(9L)).thenReturn(security);

        assertThat(service.lockedMessage(9L)).contains("锁定");
    }

    @Test
    @DisplayName("人工解锁必须填写原因并清除锁定")
    void shouldUnlockWithReason() {
        SysUserSecurity security = new SysUserSecurity();
        security.setUserId(9L);
        security.setLockUntil(LocalDateTime.now().plusMinutes(10));
        when(userSecurityMapper.selectById(9L)).thenReturn(security);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.unlock(9L, " ", "secadmin"))
                .hasMessageContaining("解锁原因");

        service.unlock(9L, "用户电话申请解锁", "secadmin");

        verify(userSecurityMapper).update(any(), any());
        verify(auditService).record(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    private SysSecurityPolicy policy(int version, int threshold, int lockMinutes) {
        SysSecurityPolicy policy = new SysSecurityPolicy();
        policy.setVersion(version);
        policy.setPasswordMinLength(8);
        policy.setPasswordComplexity("THREE_OF_FOUR");
        policy.setPasswordExpireDays(30);
        policy.setPasswordHistoryCount(2);
        policy.setForceChangeFirstLogin(1);
        policy.setLoginFailThreshold(threshold);
        policy.setLockMinutes(lockMinutes);
        policy.setFailResetMinutes(1440);
        policy.setCaptchaEnabled(1);
        policy.setSessionIdleMinutes(30);
        policy.setConcurrentSessionLimit(1);
        policy.setLoginMode("SSO_AND_LOCAL");
        policy.setLoginAuditScope("ALL");
        policy.setCurrentFlag(1);
        return policy;
    }

    private SaveSecurityPolicyRequest request() {
        SaveSecurityPolicyRequest request = new SaveSecurityPolicyRequest();
        request.setPasswordMinLength(10);
        request.setPasswordComplexity("ALL_FOUR");
        request.setPasswordExpireDays(60);
        request.setPasswordHistoryCount(3);
        request.setForceChangeFirstLogin(1);
        request.setLoginFailThreshold(5);
        request.setLockMinutes(30);
        request.setFailResetMinutes(1440);
        request.setUnlockReasonRequired(1);
        request.setCaptchaEnabled(1);
        request.setSessionIdleMinutes(20);
        request.setConcurrentSessionLimit(2);
        request.setLoginMode("SSO_AND_LOCAL");
        request.setLoginAuditScope("ALL");
        request.setChangeReason("测试变更");
        return request;
    }
}
