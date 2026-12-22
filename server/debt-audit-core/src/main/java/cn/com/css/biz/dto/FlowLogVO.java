package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class FlowLogVO {

    private Long id;
    private Long taskId;
    private Long projectId;
    private String taskName;
    private String auditTier;
    private String action;
    private String fromTier;
    private String toTier;
    private Long fromAssigneeId;
    private String fromAssigneeName;
    private Long toAssigneeId;
    private String toAssigneeName;
    private String regionCode;
    private String regionName;
    private String comment;
    private Long operatorId;
    private String operatorName;
    private LocalDateTime createTime;
}
