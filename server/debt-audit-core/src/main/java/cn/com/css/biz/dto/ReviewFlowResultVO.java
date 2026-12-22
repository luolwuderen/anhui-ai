package cn.com.css.biz.dto;

import lombok.Data;

@Data
public class ReviewFlowResultVO {

    private Long taskId;
    private Long projectId;
    private Long runProjectId;
    private String auditTier;
    private String fromTier;
    private String toTier;
    private String action;
    private String flowStatus;
    private String returnTarget;
    private String comment;
}
