package cn.com.css.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 在线会话来源 IP 聚合：同一 IP 的有效会话数与最近活跃时间。
 */
@Data
public class AuditSessionIpVO {

    private String ip;
    private long num;
    private LocalDateTime lastActiveTime;
}
