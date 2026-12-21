package cn.com.css.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 在线会话视图：关联账号与姓名，便于运维定位在线终端。
 */
@Data
public class UserSessionVO {

    private Long id;
    private Long userId;
    private String username;
    private String realName;
    private String loginType;
    private String ip;
    private LocalDateTime loginTime;
    private LocalDateTime lastActiveTime;
    private Integer status;
    private LocalDateTime logoutTime;
}
