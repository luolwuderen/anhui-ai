package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 审计工作台检索视图：保存一组筛选条件，供审计管理员之间复用。
 */
@Data
@TableName("sys_audit_view")
public class SysAuditView {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String viewName;
    private String keyword;
    private String module;
    private String username;
    private String result;
    private LocalDate startDate;
    private LocalDate endDate;
    private Integer isDefault;
    private String createBy;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
