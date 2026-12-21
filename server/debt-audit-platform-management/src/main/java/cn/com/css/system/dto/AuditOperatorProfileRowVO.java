package cn.com.css.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 操作人基线画像候选行：区间内按账号聚合的操作量、失败、夜间与越权被拒计数，
 * 偏离分与命中原因由服务层结合区间整体基线计算。
 */
@Data
public class AuditOperatorProfileRowVO {

    private String username;
    private long num;
    private long failCount;
    private long nightCount;
    private long deniedCount;
    private long moduleCount;
    private LocalDateTime firstTime;
    private LocalDateTime lastTime;
}
