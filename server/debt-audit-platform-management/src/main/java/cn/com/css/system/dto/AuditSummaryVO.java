package cn.com.css.system.dto;

import lombok.Data;

/**
 * 审计日志规模与风险计数，全部由 sys_audit_log 聚合得出。
 */
@Data
public class AuditSummaryVO {

    private long total;
    private long successCount;
    private long failCount;
    private long operatorCount;
    private long moduleCount;
    private long exportCount;
    private long nightCount;
    private long deniedGrantCount;
}
