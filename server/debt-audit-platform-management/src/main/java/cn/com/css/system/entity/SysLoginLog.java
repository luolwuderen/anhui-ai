package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_login_log")
public class SysLoginLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String username;
    private String realName;
    private String deptName;
    private String ip;
    private String client;
    private String loginType;
    private Integer success;
    private String failReason;
    private LocalDateTime createTime;
}
