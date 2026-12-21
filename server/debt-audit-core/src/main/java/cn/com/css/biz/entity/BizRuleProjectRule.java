package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_rule_project_rule")
public class BizRuleProjectRule {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String condsJson;
    private String joinType;
    private String conclusion;
    private Integer isBackup;
    private Integer enabled;
    private Integer sortNo;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
