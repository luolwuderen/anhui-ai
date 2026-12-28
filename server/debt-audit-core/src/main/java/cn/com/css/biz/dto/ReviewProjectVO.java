package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ReviewProjectVO {

    private Long runProjectId;
    private Long runId;
    private Integer roundNo;
    private Long taskId;
    private String taskName;
    private String auditTier;
    private Long projectId;
    private String projectCode;
    private String projectName;
    private String unit;
    private BigDecimal applyAmount;
    private Integer materialCompleteness;
    private String status;
    private String riskLevel;
    private String reviewStatus;
    private Integer itemTotal;
    private Integer confirmedCount;
    private String reviewResult;
    private String reviewOpinion;
    private String reviewerName;
    private LocalDateTime reviewTime;
    private LocalDateTime endTime;
}
