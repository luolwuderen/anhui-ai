package cn.com.css.biz.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 执行监控 · 执行任务列表行。
 */
@Data
public class ExecTaskVO {

    private Long taskId;
    private String name;
    private String batch;
    private String execMode;
    private String publishStatus;
    private String execStatus;
    private Integer projectCount;
    private String execRound;
    private Long workflowId;
    private Long runId;
    private Integer roundNo;
    private Integer passCount;
    private Integer failCount;
    private Integer insufficientCount;
    private Integer resultCount;
    private Integer pendingReviewCount;
    private Integer doingReviewCount;
    private Integer doneReviewCount;

    /** 从 configJson 解析的区划与审核层级。 */
    private String region;
    private String auditTier;

    /** 最近一轮执行时间与进度，供执行监控列表展示。 */
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Long durationSeconds;
    private Integer progress;

    @JsonIgnore
    private String configJson;
}
