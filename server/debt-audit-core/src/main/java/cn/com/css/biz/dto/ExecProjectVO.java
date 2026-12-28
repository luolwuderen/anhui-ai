package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 执行工作台 · 项目行。
 */
@Data
public class ExecProjectVO {

    private Long projectId;
    private String projectCode;
    private String projectName;
    private String region;
    private String batch;
    private String unit;
    private String projectType;
    private String fundField;
    private BigDecimal applyAmount;
    private BigDecimal totalInvest;
    private Integer materialCompleteness;
    private String projectStatus;
    private Integer progress;
    private String reviewStatus;
    private Integer lastRoundNo;
}
