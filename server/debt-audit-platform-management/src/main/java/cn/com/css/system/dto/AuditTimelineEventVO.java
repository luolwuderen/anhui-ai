package cn.com.css.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 操作人行为时间线事件：操作日志与登录日志统一为同一结构，按时间倒序展示。
 */
@Data
public class AuditTimelineEventVO {

    private String type;
    private Long id;
    private LocalDateTime time;
    private String module;
    private String action;
    private String target;
    private String result;
    private String ip;
    private String detail;
}
