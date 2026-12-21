package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_rule_version")
public class BizRuleVersion {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long ruleId;
    private String ruleCode;
    private String versionNo;
    private String changeNote;
    private String snapshotJson;
    private String operator;
    private LocalDateTime createTime;
}
