package cn.com.css.biz.dto;

import lombok.Data;

@Data
public class ConclusionPreviewVO {

    private String projectConclusion;
    private String conclusionName;
    private String riskLevel;
    private String riskLevelName;
    private String matchedRule;
    private String message;
}
