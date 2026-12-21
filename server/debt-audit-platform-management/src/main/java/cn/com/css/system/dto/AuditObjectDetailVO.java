package cn.com.css.system.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 审计对象全生命周期：对象规模、首末操作时间与操作事件；
 * 当对象为用户实体（sys_user#id）时，额外关联该账号的登录事件。
 */
@Data
public class AuditObjectDetailVO {

    private String module;
    private String target;
    private String account;
    private String rangeLabel;
    private long total;
    private long successCount;
    private long failCount;
    private long operatorCount;
    private LocalDateTime firstTime;
    private LocalDateTime lastTime;
    private List<AuditTimelineEventVO> events;
    private String note;
}
