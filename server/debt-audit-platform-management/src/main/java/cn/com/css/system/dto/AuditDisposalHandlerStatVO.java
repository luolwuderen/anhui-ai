package cn.com.css.system.dto;

import lombok.Data;

/**
 * 处理人处置时效：按处理人聚合处置单量、闭环量与平均闭环时长。
 */
@Data
public class AuditDisposalHandlerStatVO {

    private String handler;
    private long total;
    private long closedCount;
    private long followUpCount;
    private long overdueCount;
    /** 平均闭环时长（小时），无闭环记录时为 null。 */
    private Double avgCloseHours;
}
