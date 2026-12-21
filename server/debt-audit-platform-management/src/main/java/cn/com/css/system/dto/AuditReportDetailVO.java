package cn.com.css.system.dto;

import lombok.Data;

/**
 * 报告归档详情：带归档完整 HTML，前端直接预览与下载，不二次拼接数据。
 */
@Data
public class AuditReportDetailVO {

    private Long id;
    private String title;
    private String rangeLabel;
    private Long totalCount;
    private Long failCount;
    private String generatedBy;
    private String createTime;
    private String conditionText;
    private String html;
}
