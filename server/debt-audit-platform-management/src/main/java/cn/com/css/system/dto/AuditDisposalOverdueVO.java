package cn.com.css.system.dto;

import lombok.Data;

/**
 * 超期待跟进处置单：按待跟进时长倒序输出，便于优先处理。
 */
@Data
public class AuditDisposalOverdueVO {

    private Long id;
    private String module;
    private String target;
    private String objectLabel;
    private String handler;
    private String createTime;
    /** 已等待小时数，保留 1 位小数。 */
    private double pendingHours;
    private String remark;
}
