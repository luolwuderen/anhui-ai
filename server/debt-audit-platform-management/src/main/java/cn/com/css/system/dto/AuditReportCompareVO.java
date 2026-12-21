package cn.com.css.system.dto;

import lombok.Data;

/**
 * 归档报告对比：基准（左）与对照（右）两份归档的快照指标差，
 * 以及按各自筛选口径重新统计的模块/操作人分布差异。
 */
@Data
public class AuditReportCompareVO {

    private AuditReportArchiveVO left;
    private AuditReportArchiveVO right;
    /** 对照 - 基准。 */
    private long totalDelta;
    private long failDelta;
    private double leftFailRate;
    private double rightFailRate;
    private double failRateDelta;
    private AuditCompareSectionVO modules;
    private AuditCompareSectionVO operators;
    private String note;
}
