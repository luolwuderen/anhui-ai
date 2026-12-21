package cn.com.css.system.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class SaveSecurityPolicyRequest {

    @Min(value = 6, message = "口令最小长度不能小于 6")
    @Max(value = 32, message = "口令最小长度不能大于 32")
    private Integer passwordMinLength;

    @NotBlank(message = "口令复杂度不能为空")
    private String passwordComplexity;

    @Min(value = 0, message = "口令有效期不能小于 0")
    private Integer passwordExpireDays;

    @Min(value = 0, message = "历史口令次数不能小于 0")
    private Integer passwordHistoryCount;

    private Integer forceChangeFirstLogin;

    @Min(value = 1, message = "失败锁定阈值不能小于 1")
    private Integer loginFailThreshold;

    @Min(value = 1, message = "锁定时长不能小于 1")
    private Integer lockMinutes;

    @Min(value = 1, message = "失败计数清零周期不能小于 1")
    private Integer failResetMinutes;

    private Integer unlockReasonRequired;

    private Integer captchaEnabled;

    @Min(value = 1, message = "会话空闲超时不能小于 1")
    private Integer sessionIdleMinutes;

    @Min(value = 1, message = "并发会话数不能小于 1")
    private Integer concurrentSessionLimit;

    @NotBlank(message = "登录方式不能为空")
    private String loginMode;

    @NotBlank(message = "登录审计范围不能为空")
    private String loginAuditScope;

    private String changeReason;
}
