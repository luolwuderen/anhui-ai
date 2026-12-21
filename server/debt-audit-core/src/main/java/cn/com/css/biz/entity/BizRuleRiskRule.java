package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_rule_risk_rule")
public class BizRuleRiskRule {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String op;
    private Integer threshold;
    private String riskLevel;
    private Integer enabled;
    private Integer sortNo;
    private LocalDateTime createTime;
}
