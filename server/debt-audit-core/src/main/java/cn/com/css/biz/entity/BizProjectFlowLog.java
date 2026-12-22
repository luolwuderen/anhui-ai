package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_project_flow_log")
public class BizProjectFlowLog {

    public static final String ACTION_ASSIGN = "ASSIGN";
    public static final String ACTION_REASSIGN = "REASSIGN";
    public static final String ACTION_REGION_ASSIGN = "REGION_ASSIGN";
    public static final String ACTION_PROJECT_REMOVED = "PROJECT_REMOVED";
    public static final String ACTION_REPORT_PROVINCE = "REPORT_PROVINCE";
    public static final String ACTION_REVIEW_COMPLETE = "REVIEW_COMPLETE";
    public static final String ACTION_RETURN_COUNTY = "RETURN_COUNTY";
    public static final String ACTION_RETURN_CITY = "RETURN_CITY";

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long taskId;
    private Long projectId;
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
