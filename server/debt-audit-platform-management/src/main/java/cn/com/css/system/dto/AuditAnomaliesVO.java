package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

/**
 * 异常行为核查：失败登录、高频操作、越权授予被拒与夜间操作，均按所选区间实时聚合。
 */
@Data
public class AuditAnomaliesVO {

    private String rangeLabel;
    private long failedLoginTotal;
    private List<WorkbenchKVVO> failedLoginTop;
    private List<WorkbenchKVVO> frequentOperators;
    private List<WorkbenchKVVO> deniedGrants;
    private List<WorkbenchKVVO> nightOperators;
    private AuditThresholdVO thresholds;
    private String note;
}
