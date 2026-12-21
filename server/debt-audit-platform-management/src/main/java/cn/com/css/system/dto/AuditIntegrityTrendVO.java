package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

/**
 * 完整性校验趋势：最近若干次快照 + 通过/失败计数，并标记最近一次是否恶化。
 */
@Data
public class AuditIntegrityTrendVO {

    private List<AuditIntegritySnapshotVO> snapshots;
    private long passCount;
    private long failCount;
    private String latestStatus;
    private String latestCheckedAt;
    /** 最近一次相对上一次是否恶化：PASS→FAIL 或断点数增加。 */
    private boolean worsened;
    /** 最近一次断点数相对上一次的变化量。 */
    private long brokenDelta;
    private String note;
}
