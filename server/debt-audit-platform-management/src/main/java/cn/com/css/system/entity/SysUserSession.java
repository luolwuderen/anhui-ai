package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_user_session")
public class SysUserSession {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String jti;
    private String loginType;
    private String ip;
    private LocalDateTime loginTime;
    private LocalDateTime lastActiveTime;
    private Integer status;
    private LocalDateTime logoutTime;
}
