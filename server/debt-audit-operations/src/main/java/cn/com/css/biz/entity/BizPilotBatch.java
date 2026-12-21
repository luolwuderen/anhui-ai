package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("biz_pilot_batch")
public class BizPilotBatch {

    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_STOPPED = "STOPPED";

    @TableId(type = IdType.AUTO)
    private Long id;
    private String batchNo;
    private String name;
    private String batchName;
    private Long taskId;
    private String taskName;
    private Long runId;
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
    private Long createdBy;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
