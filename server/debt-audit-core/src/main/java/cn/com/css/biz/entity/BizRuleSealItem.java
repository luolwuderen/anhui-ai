package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_rule_seal_item")
public class BizRuleSealItem {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long ruleId;
    private String docName;
    private String pageRegion;
    private String sealType;
    private String expectedUnit;
    private Integer sealOrder;
    private Integer required;
    private Integer consistency;
    private Integer sortNo;
    private LocalDateTime createTime;
}
