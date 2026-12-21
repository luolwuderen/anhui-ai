package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 审计日志导出记录：保存导出范围、筛选条件与条数，用于留痕核对与重新导出。
 */
@Data
@TableName("sys_audit_export")
public class SysAuditExport {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String scope;
    private String scopeLabel;
    private String keyword;
    private String module;
    private String username;
    private String result;
    private LocalDate startDate;
    private LocalDate endDate;
    private Integer rowCount;
    private String fileName;
    private String operator;
    private LocalDateTime createTime;
}
