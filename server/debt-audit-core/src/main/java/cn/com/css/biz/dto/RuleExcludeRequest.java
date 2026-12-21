package cn.com.css.biz.dto;

import lombok.Data;

@Data
public class RuleExcludeRequest {

    private Long projectId;
    private String projectCode;
    private String projectName;
    private Long ruleId;
    private String reason;
}
