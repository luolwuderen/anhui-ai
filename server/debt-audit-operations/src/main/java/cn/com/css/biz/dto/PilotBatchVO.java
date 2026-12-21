package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class PilotBatchVO {

    private Long id;
    private String batchNo;
    private String name;
    private String batchName;
    private Long taskId;
    private String taskName;
    private Long runId;
    private Integer roundNo;
    private String status;
    private Integer projectCount;
    private Integer passCount;
    private Integer failCount;
    private Integer insufficientCount;
    private BigDecimal avgDuration;
    private Integer p95Duration;
    private Integer maxDuration;
    private BigDecimal throughput;
    private Integer sampleCount;
    private Integer consistentCount;
    private BigDecimal consistencyRate;
    private String operator;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String remark;
    private LocalDateTime createTime;
}
