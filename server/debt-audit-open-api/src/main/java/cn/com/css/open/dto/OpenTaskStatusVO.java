package cn.com.css.open.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 开放接口任务状态视图（T11-13）：任务与最近一轮执行概况，不含配置明细。
 */
@Data
public class OpenTaskStatusVO {

    private Long taskId;
    private String taskName;
    private String batch;
    private String publishStatus;
    private String execStatus;
    private Integer projectCount;

    private Long runId;
    private Integer roundNo;
    private String runStatus;
    private Integer totalCount;
    private Integer passCount;
    private Integer failCount;
    private Integer insufficientCount;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
}
