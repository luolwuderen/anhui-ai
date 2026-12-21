package cn.com.css.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审计对象聚合行：按模块 + 操作对象统计操作次数、操作人、失败数与首末操作时间。
 */
@Data
public class AuditObjectRowVO {

    private String module;
    private String target;
    private long num;
    private long operatorCount;
    private long failCount;
    private LocalDateTime firstTime;
    private LocalDateTime lastTime;
}
