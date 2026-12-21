package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

/**
 * 完整性校验快照：一次留存时的校验口径、状态与断点日志，供趋势与复核使用。
 */
@Data
public class AuditIntegritySnapshotVO {

    private Long id;
    private long total;
    private long checked;
    private long linkedCount;
    private long brokenCount;
    private Long firstBrokenId;
    /** 断点日志 ID，按日志 ID 升序。 */
    private List<Long> breakIds;
    private boolean genesisOk;
    private boolean limited;
    private String status;
    private String checkedAt;
    private String operator;
}
