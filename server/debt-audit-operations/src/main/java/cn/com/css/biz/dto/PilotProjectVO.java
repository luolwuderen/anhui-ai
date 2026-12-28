package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class PilotProjectVO {

    private Long id;
    private Long projectId;
    private String projectCode;
    private String projectName;
    private String unit;
    private String projectType;
    private BigDecimal applyAmount;
    private Integer materialCompleteness;
    private Long runProjectId;
    private String status;
    private String riskLevel;
    private String reviewStatus;
    private String reviewResult;
    private Integer itemTotal;
    private Integer duration;
    private String message;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
}
