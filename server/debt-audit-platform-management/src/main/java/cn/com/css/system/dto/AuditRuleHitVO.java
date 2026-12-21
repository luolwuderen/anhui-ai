package cn.com.css.system.dto;

import lombok.Data;

/**
 * 单条规则在选定区间上的评估结果：当前指标值与阈值对比。
 */
@Data
public class AuditRuleHitVO {

    private Long ruleId;
    private String name;
    private String metricLabel;
    private String conditionText;
    private String metricValue;
    private String threshold;
    private boolean hit;
}
