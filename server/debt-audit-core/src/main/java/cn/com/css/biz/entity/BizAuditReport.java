package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_audit_report")
public class BizAuditReport {

    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_FINAL = "FINAL";
    public static final String STATUS_ARCHIVED = "ARCHIVED";

    public static final String WATERMARK_DRAFT = "初稿 · 仅供复核";
    public static final String WATERMARK_FINAL = "内部审核 · 不得外传";

    @TableId(type = IdType.AUTO)
    private Long id;
    private String reportNo;
    private Long projectId;
    private String projectCode;
    private String projectName;
    private String batchName;
    private Long taskId;
    private String taskName;
    private Long runId;
    private Long runProjectId;
    private String conclusion;
    private String riskLevel;
    private String status;
    private Long templateId;
    private String templateName;
    private String templateVersion;
    private String contentHtml;
    private String contentJson;
    private Long generatedBy;
    private String generatedName;
    private LocalDateTime generatedTime;
    private Long finalizedBy;
    private String finalizedName;
    private LocalDateTime finalizedTime;
    private Long archivedBy;
    private String archivedName;
    private LocalDateTime archivedTime;
    private Integer caseFlag;
    private String caseTitle;
    private Long caseKbId;
    private String caseKbCode;
    private String caseKbName;
    private String caseMaskJson;
    private String caseMarkedBy;
    private LocalDateTime caseMarkedAt;
    private String versionNo;
    private String watermark;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
