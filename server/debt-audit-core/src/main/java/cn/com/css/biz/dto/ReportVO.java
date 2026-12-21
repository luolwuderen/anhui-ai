package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ReportVO {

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
    private String watermark;
    private Integer caseFlag;
    private String caseTitle;
    private String caseKbCode;
    private String caseKbName;
    private String caseMaskJson;
    private String generatedName;
    private LocalDateTime generatedTime;
    private String finalizedName;
    private LocalDateTime finalizedTime;
    private String archivedName;
    private LocalDateTime archivedTime;
    private String pdfSm3;
    private Integer pdfSize;
    private String contentSm3;
    private String signMode;
    private String signNo;
    private String signOrg;
    private LocalDateTime signTime;
    private Integer exportCount;
    private LocalDateTime lastExportTime;
}
