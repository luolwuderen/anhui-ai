package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_security_policy")
public class SysSecurityPolicy {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Integer version;
    private Integer passwordMinLength;
    private String passwordComplexity;
    private Integer passwordExpireDays;
    private Integer passwordHistoryCount;
    private Integer forceChangeFirstLogin;
    private Integer loginFailThreshold;
    private Integer lockMinutes;
    private Integer failResetMinutes;
    private Integer unlockReasonRequired;
    private Integer captchaEnabled;
    private Integer sessionIdleMinutes;
    private Integer concurrentSessionLimit;
    private String loginMode;
    private String loginAuditScope;
    private Integer currentFlag;
    private String operator;
    private String changeReason;
    private LocalDateTime createTime;
}
