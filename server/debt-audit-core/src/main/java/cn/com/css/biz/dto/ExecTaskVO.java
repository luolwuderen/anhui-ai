package cn.com.css.biz.dto;

import lombok.Data;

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
}
