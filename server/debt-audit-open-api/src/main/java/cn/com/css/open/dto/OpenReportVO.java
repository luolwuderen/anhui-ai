package cn.com.css.open.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 开放接口报告视图（T11-13）：只返回状态与结论摘要，不返回报告正文 HTML。
 */
@Data
public class OpenReportVO {

    private Long id;
    private String reportNo;
    private String projectCode;
    private String projectName;
    private String taskName;
    private String conclusion;
    private String riskLevel;
    private String status;
    private String versionNo;
    private LocalDateTime generatedTime;
    private LocalDateTime finalizedTime;
    private LocalDateTime archivedTime;
}
