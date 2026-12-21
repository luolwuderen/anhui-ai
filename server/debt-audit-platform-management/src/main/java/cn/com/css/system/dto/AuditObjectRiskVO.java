package cn.com.css.system.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 操作对象风险画像：对象维度基础聚合 + 失败比、夜间占比、越权关联与高频加权后的风险分，
 * 并回显该对象的核查处置状态。风险分由服务层按系统阈值实时计算，不落库。
 */
@Data
public class AuditObjectRiskVO {

    private String module;
    private String target;
    private String account;
    private long num;
    private long operatorCount;
    private long failCount;
    private long nightCount;
    private long deniedCount;
    private LocalDateTime firstTime;
    private LocalDateTime lastTime;

    /** 失败率（百分比整数）。 */
    private int failRate;
    /** 夜间操作占比（百分比整数）。 */
    private int nightRate;
    /** 操作次数相对候选对象均值的倍数，保留一位小数。 */
    private double numRatio;
    /** 风险分 0—100。 */
    private int riskScore;
    /** 风险等级：high / medium / low。 */
    private String riskLevel;
    /** 风险命中原因，服务于人工复核。 */
    private List<String> reasons;
    /** 处置建议。 */
    private String advice;

    /** 处置状态：为空表示未处置。 */
    private Long disposalId;
    private String disposalStatus;
    private String disposalStatusLabel;
    private String disposalRemark;
    private String disposalHandler;
    private LocalDateTime disposalHandleTime;
}
