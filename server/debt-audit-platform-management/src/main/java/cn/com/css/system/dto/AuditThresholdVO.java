package cn.com.css.system.dto;

import lombok.Data;

/**
 * 审计核查阈值：来自 sys_param，是夜间时段、高频判定与失败率预警的唯一口径来源。
 */
@Data
public class AuditThresholdVO {

    private int nightStart;
    private int nightEnd;
    private int frequentFactor;
    private int frequentMin;
    private int failRate;
    private String note;
}
