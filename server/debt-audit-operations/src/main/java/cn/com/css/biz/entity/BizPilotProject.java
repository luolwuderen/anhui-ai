package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("biz_pilot_project")
public class BizPilotProject {

    public static final String STATUS_PENDING = "PENDING";

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long batchId;
    private Long projectId;
    private String projectCode;
    private String projectName;
    private String unit;
    private String projectType;
    private BigDecimal applyAmount;
    /** 创建试点批次时的材料完整度快照（百分比）。 */
    private Integer materialCompleteness;
    private Long runId;
    private Long runProjectId;
    private String status;
    private String riskLevel;
    private String reviewStatus;
    private String reviewResult;
    private Integer itemTotal;
    private Integer duration;
    private String message;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
