package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_audit_log")
public class SysAuditLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String username;
    private String module;
    private String action;
    private String target;
    private String result;
    private String detail;
    private String ip;
    private String prevHash;
    private String hash;
    private LocalDateTime createTime;

    /** 查询时由用户当前角色补充，不落库。 */
    @TableField(exist = false)
    private String roleName;
}
