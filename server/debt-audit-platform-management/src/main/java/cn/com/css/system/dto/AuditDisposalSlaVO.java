package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

/**
 * 处置时效看板：状态分布、闭环率、超期待跟进与处理人时效，只读聚合不写留痕。
 */
@Data
public class AuditDisposalSlaVO {

    /** 超时时长（小时），待跟进超过该时长即计入超时。 */
    private int slaHours;
    private long total;
    private long followUpCount;
    private long confirmedCount;
    private long falsePositiveCount;
    private long closedCount;
    /** 闭环率（已核查 + 误报）/ 总数，百分比，保留 1 位小数。 */
    private double closeRate;
    private long overdueCount;
    /** 平均闭环时长（小时），无闭环记录时为 null。 */
    private Double avgCloseHours;
    /** 最久待跟进时长（小时），无待跟进记录时为 null。 */
    private Double oldestPendingHours;
    private List<AuditDisposalOverdueVO> overdue;
    private List<AuditDisposalHandlerStatVO> handlers;
    private String generatedAt;
    private String note;
}
