package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

/**
 * 区间对比分区：单个维度（模块或操作人）的新增/增加 TOP 与减少 TOP。
 */
@Data
public class AuditCompareSectionVO {

    private String label;
    /** 上一区间无记录、当前出现的新增来源数。 */
    private long newCount;
    /** 条数发生变化的维度数。 */
    private long changedCount;
    private List<AuditDeltaRowVO> increases;
    private List<AuditDeltaRowVO> decreases;
}
