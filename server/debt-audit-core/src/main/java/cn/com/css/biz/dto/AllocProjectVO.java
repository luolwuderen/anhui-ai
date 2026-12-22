package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class AllocProjectVO {

    private Long taskId;
    private String taskName;
    private String auditTier;
    private String dataSource;

    private Long projectId;
    private String projectCode;
    private String projectName;
    private String regionCode;
    private String regionName;
    private String unit;
    private String batch;
    private BigDecimal applyAmount;

    private Long assigneeId;
    private String assigneeName;
    private String assignType;
    private LocalDateTime assignedAt;

    private Long runId;
    private Long runProjectId;
    private String runStatus;
    private String reviewStatus;
    private String flowStatus;
    private String flowNode;
    private String flowRemark;
    private Long flowRunProjectId;
    private LocalDateTime reportedAt;
    private LocalDateTime returnedAt;
    private LocalDateTime finishedAt;
    private String returnTarget;
    private LocalDateTime sourceReportedAt;
    private String errorMessage;
}
