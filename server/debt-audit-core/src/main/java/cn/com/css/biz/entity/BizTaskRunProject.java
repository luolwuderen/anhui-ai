package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_task_run_project")
public class BizTaskRunProject {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_PASS = "PASS";
    public static final String STATUS_FAIL = "FAIL";
    public static final String STATUS_INSUFFICIENT = "INSUFFICIENT";

    public static final String REVIEW_PENDING = "PENDING";
    public static final String REVIEW_DOING = "DOING";
    public static final String REVIEW_DONE = "DONE";

    public static final String RESULT_PASS = "PASS";
    public static final String RESULT_FAIL = "FAIL";
    public static final String RESULT_INSUFFICIENT = "INSUFFICIENT";

    public static final String RISK_LOW = "LOW";
    public static final String RISK_MID = "MID";
    public static final String RISK_HIGH = "HIGH";

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long runId;
    private Long taskId;
    private Long projectId;
    private String status;
    private Integer progress;
    /** 该项目对应的流程运行 ID（绑定工作流时按项目逐个提交） */
    private Long workflowRunId;
    /** 项目执行失败或无结论原因 */
    private String errorMessage;
    private String reviewStatus;
    private String riskLevel;
    private Integer itemTotal;
    private Integer confirmedCount;
    private String reviewResult;
    private String reviewOpinion;
    private Long reviewerId;
    private String reviewerName;
    private LocalDateTime reviewTime;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
}
