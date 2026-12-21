package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

/**
 * 操作人行为基线画像：账号维度操作量、失败率、夜间占比、越权被拒、常用时段与主要模块，
 * 相对区间整体基线计算 0—100 偏离分，并给出命中原因与核查建议。
 */
@Data
public class AuditOperatorBaselineVO {

    private String username;
    private long num;
    private long failCount;
    private int failRate;
    private long nightCount;
    private int nightRate;
    private long deniedCount;
    private long moduleCount;
    /** 操作量占区间总操作数比例（百分比整数）。 */
    private int opsShare;
    /** 操作次数相对区间人均的倍数，保留一位小数。 */
    private double opsRatio;
    private String topModule;
    /** 主要模块操作占比（百分比整数）。 */
    private int topModuleShare;
    /** 常用时段，取操作最多的 2 个小时。 */
    private List<String> topHours;
    /** 偏离分 0—100。 */
    private int deviationScore;
    /** 偏离等级：high / medium / low。 */
    private String deviationLevel;
    private List<String> reasons;
    private String advice;
}
