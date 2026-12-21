package cn.com.css.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户生命周期事件：建号、授权、登录、口令与锁定状态按时间合并展示。
 */
@Data
public class UserTimelineVO {

    private LocalDateTime time;
    /** CREATE / GRANT / LOGIN / PASSWORD / LOCK */
    private String type;
    private String title;
    private String detail;
    /** green / blue / red / amber / gray */
    private String color;
}
