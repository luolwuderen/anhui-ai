package cn.com.css.system.dto;

import lombok.Data;

/**
 * 区间整体行为基线：同筛选条件下的失败率、夜间占比与人均操作量，用于对照单个账号的偏离。
 */
@Data
public class AuditBaselineVO {

    private long total;
    private long operatorCount;
    private long failCount;
    private int failRate;
    private int nightRate;
    private double avgOps;
}
