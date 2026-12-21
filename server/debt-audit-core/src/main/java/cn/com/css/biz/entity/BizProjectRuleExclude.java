package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_project_rule_exclude")
public class BizProjectRuleExclude {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long projectId;
    private String projectCode;
    private String projectName;
    private Long ruleId;
    private String ruleCode;
    private String ruleName;
    private String reason;
    private String operator;
    private Integer restored;
    private String restoreBy;
    private LocalDateTime restoreTime;
    private LocalDateTime createTime;
}
