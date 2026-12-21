package cn.com.css.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class UserSecurityVO {

    private Integer failCount;
    private LocalDateTime lockUntil;
    private LocalDateTime passwordUpdateTime;
    private Integer mustChangePassword;
}
