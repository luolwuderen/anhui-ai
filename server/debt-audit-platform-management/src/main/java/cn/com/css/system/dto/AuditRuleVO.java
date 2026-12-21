package cn.com.css.system.dto;

import lombok.Data;

/**
 * 自定义异常规则：返回规则口径、条件文案与创建信息。
 */
@Data
public class AuditRuleVO {

    private Long id;
    private String name;
    private String metric;
    private String metricLabel;
    private String comparator;
    private String comparatorLabel;
    private String threshold;
    private boolean enabled;
    /** 条件文案，如「失败率 ≥ 20」。 */
    private String conditionText;
    private String createdBy;
    private String createTime;
}
