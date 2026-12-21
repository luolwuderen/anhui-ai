package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_rule_ocr_item")
public class BizRuleOcrItem {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long ruleId;
    private String pageNo;
    private String itemName;
    private String expectText;
    private Integer minCount;
    private String tip;
    private Integer sortNo;
    private LocalDateTime createTime;
}
