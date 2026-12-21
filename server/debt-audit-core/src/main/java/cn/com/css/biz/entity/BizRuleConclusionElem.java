package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_rule_conclusion_elem")
public class BizRuleConclusionElem {

    public static final String SCOPE_ITEM = "ITEM";
    public static final String SCOPE_PROJECT = "PROJECT";
    public static final String TYPE_ENUM = "ENUM";
    public static final String TYPE_TEXT = "TEXT";
    public static final String TYPE_SWITCH = "SWITCH";

    @TableId(type = IdType.AUTO)
    private Long id;
    private String scope;
    private String code;
    private String name;
    private String elemType;
    private Integer required;
    private String description;
    private String prompt;
    private String textTemplate;
    private Integer showFlag;
    private Integer sortNo;
    private String status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
