package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_grant_log")
public class SysGrantLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long roleId;
    private String dataScope;
    private String expireType;
    private String reason;
    private String operator;
    private String beforeValue;
    private String afterValue;
    private LocalDateTime createTime;
}
