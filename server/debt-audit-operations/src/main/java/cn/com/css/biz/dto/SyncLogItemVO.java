package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 数据对接 · 同步明细行（项目维度）。
 */
@Data
public class SyncLogItemVO {

    private Long id;
    private Long logId;
    private String batchNo;
    private String direction;
    private String bizType;
    private String triggerType;
    private Long projectId;
    private String projectCode;
    private String projectName;
    private String projectBatch;
    private String reviewResult;
    private String status;
    private String message;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private LocalDateTime createTime;
}
