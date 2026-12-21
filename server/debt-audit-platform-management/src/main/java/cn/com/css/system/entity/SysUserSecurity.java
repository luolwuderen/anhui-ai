package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_user_security")
public class SysUserSecurity {

    @TableId(value = "user_id", type = IdType.INPUT)
    private Long userId;
    private Integer failCount;
    private LocalDateTime lockUntil;
    private LocalDateTime passwordUpdateTime;
    private Integer mustChangePassword;
    private LocalDateTime lastFailTime;
    private LocalDateTime updateTime;
}
