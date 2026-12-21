package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_sync_log")
public class BizSyncLog {

    public static final String DIRECTION_IN = "INBOUND";
    public static final String DIRECTION_OUT = "OUTBOUND";

    public static final String TYPE_PROJECT = "PROJECT_REVIEW";
    public static final String TYPE_RESULT = "REVIEW_RESULT";

    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_PARTIAL = "PARTIAL";
    public static final String STATUS_FAILED = "FAILED";

    public static final String TRIGGER_AUTO = "AUTO";
    public static final String TRIGGER_MANUAL = "MANUAL";
    public static final String TRIGGER_RETRY = "RETRY";

    @TableId(type = IdType.AUTO)
    private Long id;
    private String direction;
    private String bizType;
    private String triggerType;
    private String batchNo;
    private String status;
    private Integer totalCount;
    private Integer successCount;
    private Integer failCount;
    private String message;
    private String requestId;
    private String errorCode;
    private Long durationMs;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Long createBy;
    private LocalDateTime createTime;
}
