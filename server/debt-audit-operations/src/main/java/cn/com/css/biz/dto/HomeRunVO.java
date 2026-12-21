package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 首页最近执行记录。
 */
@Data
public class HomeRunVO {

    private Long runId;
    private Long taskId;
    private String taskName;
    private Integer roundNo;
    private String status;
    private Integer totalCount;
    private Integer passCount;
    private Integer failCount;
    private Integer insufficientCount;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
}
