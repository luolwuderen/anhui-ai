package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 审计摘要报告归档：保存生成时的完整 HTML 与筛选口径，用于历史回看与再次下载。
 */
@Data
@TableName("sys_audit_report")
public class SysAuditReport {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String title;
    private String rangeLabel;
    private String keyword;
    private String module;
    private String username;
    private String result;
    private LocalDate startDate;
    private LocalDate endDate;
    private Long totalCount;
    private Long failCount;
    private String htmlContent;
    private String generatedBy;
    private LocalDateTime createTime;
}
