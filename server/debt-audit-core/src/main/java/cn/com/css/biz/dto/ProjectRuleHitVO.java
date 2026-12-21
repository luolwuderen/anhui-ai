package cn.com.css.biz.dto;

import lombok.Data;

/**
 * 项目级规则命中项：取该任务最新一轮执行中，该项目各审核维度的规则执行结果。
 */
@Data
public class ProjectRuleHitVO {

    private Long id;
    private String dim;
    private String ruleCode;
    private String ruleDesc;
    private String riskLevel;
    private String conclusion;
    private String basis;
    private String hint;
    private String summary;
    private String locationFile;
    private String locationField;
    private String confirmResult;
    private String confirmOpinion;
    private Integer confirmed;
    private Long runId;
}
