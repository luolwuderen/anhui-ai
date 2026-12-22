package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_project_assignment")
public class BizProjectAssignment {

    public static final String TYPE_SINGLE = "SINGLE";
    public static final String TYPE_REGION = "REGION";

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long taskId;
    private Long projectId;
    private Long tenantId;
    private String auditTier;
    private String regionCode;
    private String regionName;
    private Long assigneeId;
    private String assigneeName;
    private Long assignedBy;
    private String assignedByName;
    private String assignType;
    private String flowStatus;
    private Long flowRunProjectId;
    private String flowRemark;
    private LocalDateTime reportedAt;
    private LocalDateTime returnedAt;
    private LocalDateTime finishedAt;
    private String returnTarget;
    private LocalDateTime assignedAt;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public static final String FLOW_AI_PENDING = "AI_PENDING";
    public static final String FLOW_REVIEW_PENDING = "REVIEW_PENDING";
    public static final String FLOW_PROVINCE_REPORTED = "PROVINCE_REPORTED";
    public static final String FLOW_RETURNED = "RETURNED";
    public static final String FLOW_REVIEW_DONE = "REVIEW_DONE";

    public static final String TARGET_COUNTY = "COUNTY";
    public static final String TARGET_CITY = "CITY";
}
