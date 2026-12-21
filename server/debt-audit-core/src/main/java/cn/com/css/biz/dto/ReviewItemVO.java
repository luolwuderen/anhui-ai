package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ReviewItemVO {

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
    private Boolean confirmed;
    private String confirmBy;
    private LocalDateTime confirmTime;
    private Integer sort;
}
