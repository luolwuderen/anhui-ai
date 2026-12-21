package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 执行记录 · 单轮次。
 */
@Data
public class ExecRecordVO {

    private Long runId;
    private Integer roundNo;
    private String status;
    private Integer totalCount;
    private Integer passCount;
    private Integer failCount;
    private Integer insufficientCount;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private List<ExecRecordProjectVO> projects;
}
