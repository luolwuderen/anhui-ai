package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 场景提示词版本（T11-03）：同一场景与变体下按版本号递增，发布后运行时生效。
 */
@Data
@TableName("biz_ai_prompt")
public class BizAiPrompt {

    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_PUBLISHED = "PUBLISHED";
    public static final String STATUS_ARCHIVED = "ARCHIVED";

    public static final String VARIANT_DEFAULT = "DEFAULT";
    public static final String VARIANT_SINGLE = "SINGLE";
    public static final String VARIANT_BATCH = "BATCH";

    @TableId(type = IdType.AUTO)
    private Long id;
    private String scene;
    private String variant;
    private Integer version;
    private String systemPrompt;
    private String userTemplate;
    /** 用户模板占位符，逗号分隔 */
    private String variables;
    private String status;
    /** 是否内置纳管版本（迁移预置的内置默认） */
    private Integer builtin;
    private String remark;
    private String operator;
    private LocalDateTime publishTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
