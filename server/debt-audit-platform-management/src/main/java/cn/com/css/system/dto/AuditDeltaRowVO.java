package cn.com.css.system.dto;

import lombok.Data;

/**
 * 区间对比行：同一维度（模块或操作人）在当前区间与上一等长区间的条数差与趋势。
 */
@Data
public class AuditDeltaRowVO {

    private String name;
    private long current;
    private long previous;
    private long delta;
    /** 相对上一区间的变化百分比，上一区间为 0 时不给值。 */
    private Integer deltaPercent;
    /** 趋势：NEW 新增 / UP 增加 / DOWN 减少 / FLAT 持平。 */
    private String trend;
}
