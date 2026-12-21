package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_rule_conclusion_item")
public class BizRuleConclusionItem {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long elemId;
    private String elemCode;
    private String code;
    private String name;
    private String color;
    private String basis;
    private Integer isBackup;
    private Integer sortNo;
    private String status;
    private LocalDateTime createTime;
}
