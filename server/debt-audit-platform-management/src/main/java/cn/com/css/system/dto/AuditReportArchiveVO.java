package cn.com.css.system.dto;

import lombok.Data;

/**
 * 报告归档列表项：仅元信息，不含 HTML，避免列表接口返回大字段。
 */
@Data
public class AuditReportArchiveVO {

    private Long id;
    private String title;
    private String rangeLabel;
    private String keyword;
    private String module;
    private String username;
    private String result;
    private String startDate;
    private String endDate;
    private Long totalCount;
    private Long failCount;
    private String generatedBy;
    private String createTime;
    private String conditionText;
}
