package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

/**
 * 审计工作台分析结果：规模计数、按日趋势、模块与操作人分布。
 */
@Data
public class AuditAnalysisVO {

    private AuditSummaryVO summary;
    private AuditSummaryVO previousSummary;
    private List<WorkbenchBarVO> trend;
    private List<WorkbenchBarVO> hourStats;
    private List<WorkbenchKVVO> moduleStats;
    private List<WorkbenchKVVO> operatorTop;
    private List<WorkbenchKVVO> resultStats;
    private AuditThresholdVO thresholds;
    private String rangeLabel;
    private String previousRangeLabel;
}
