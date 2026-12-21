package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("biz_rule_strategy_rel")
public class BizRuleStrategyRel {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long strategyId;
    private Long ruleId;
    private String ruleCode;
    private Integer sortNo;
}
