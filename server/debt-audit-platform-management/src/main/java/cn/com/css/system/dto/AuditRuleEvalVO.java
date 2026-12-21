package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

/**
 * 自定义异常规则评估结果：区间口径、逐条命中情况与命中数。
 */
@Data
public class AuditRuleEvalVO {

    private String rangeLabel;
    private long evaluatedCount;
    private long hitCount;
    private List<AuditRuleHitVO> hits;
    private String note;
}
