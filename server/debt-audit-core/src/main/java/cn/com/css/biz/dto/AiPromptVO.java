package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 场景提示词版本（T11-03）。
 */
@Data
public class AiPromptVO {

    private Long id;
    private String scene;
    private String sceneName;
    private String variant;
    private String variantName;
    private Integer version;
    private String systemPrompt;
    private String userTemplate;
    private String variables;
    private String status;
    private String statusName;
    /** 是否迁移预置的内置版本 */
    private Boolean builtin;
    /** 是否当前生效版本 */
    private Boolean effective;
    private String remark;
    private String operator;
    private LocalDateTime publishTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
