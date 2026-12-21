package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

/**
 * 操作人行为时间线：合并操作日志与登录日志，按发生时间倒序。
 */
@Data
public class AuditTimelineVO {

    private String username;
    private String rangeLabel;
    private List<AuditTimelineEventVO> events;
    private String note;
}
