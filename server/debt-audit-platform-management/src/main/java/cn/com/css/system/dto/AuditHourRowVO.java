package cn.com.css.system.dto;

import lombok.Data;

/**
 * 按小时聚合的原始计数，服务层补齐 0—23 点后转为分布柱状图。
 */
@Data
public class AuditHourRowVO {

    private Integer hour;
    private long num;
    private long extra;
}
