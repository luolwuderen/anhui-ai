package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_rule_case")
public class BizRuleCase {

    public static final String TYPE_POSITIVE = "POSITIVE";
    public static final String TYPE_NEGATIVE = "NEGATIVE";
    public static final String TYPE_BOUNDARY = "BOUNDARY";
    public static final String TYPE_INSUFFICIENT = "INSUFFICIENT";

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long ruleId;
    private String ruleCode;
    private String caseNo;
    private String caseType;
    private String title;
    private String inputJson;
    private String expectedConclusion;
    private String expectedBasis;
    private String lastConclusion;
    private Integer lastPass;
    private LocalDateTime lastRunTime;
    private Integer sortNo;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
