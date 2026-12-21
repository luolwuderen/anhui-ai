package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ReportItemVO {

    private Long id;
    private Integer sort;
    private String dim;
    private String ruleCode;
    private String ruleDesc;
    private String aiConclusion;
    private String aiBasis;
    private String aiSummary;
    private String confirmConclusion;
    private String confirmOpinion;
    private Boolean confirmed;
    private String riskLevel;
    private String traceJson;
    private String locationFile;
    private String locationField;
    private LocalDateTime createTime;
}
