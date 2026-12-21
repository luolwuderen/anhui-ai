package cn.com.css.system.dto;

import lombok.Data;

/**
 * 操作人分时聚合：用于归纳账号常用时段。
 */
@Data
public class AuditOperatorHourRowVO {

    private String username;
    private int hour;
    private long num;
}
