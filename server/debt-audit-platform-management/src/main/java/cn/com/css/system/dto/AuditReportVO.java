package cn.com.css.system.dto;

import lombok.Data;

/**
 * 审计摘要报告：服务端生成自包含 HTML，前端仅预览与下载，不二次拼接数据。
 */
@Data
public class AuditReportVO {

    private Long archiveId;
    private String title;
    private String rangeLabel;
    private String generatedAt;
    private String html;
}
