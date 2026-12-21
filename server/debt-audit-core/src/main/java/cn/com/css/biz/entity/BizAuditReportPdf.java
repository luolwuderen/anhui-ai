package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 报告 PDF 留痕：终稿生成后固化 PDF 文件、摘要与签章信息。
 * 与报告主表分表存放，避免列表查询加载大字段。
 */
@Data
@TableName("biz_audit_report_pdf")
public class BizAuditReportPdf {

    public static final String SIGN_HASH = "HASH";
    public static final String SIGN_CA = "CA";

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long reportId;
    private byte[] pdfContent;
    private String pdfSm3;
    private Integer pdfSize;
    private String contentSm3;
    private String signMode;
    private String signNo;
    private String signOrg;
    private LocalDateTime signTime;
    private Integer exportCount;
    private LocalDateTime lastExportTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
