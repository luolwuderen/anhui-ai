package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

/**
 * 操作日志哈希链校验结果：比对 prev_hash 与上一条 hash 的链式关系，并给出断点明细。
 */
@Data
public class AuditIntegrityVO {

    private long total;
    private long checked;
    private long linkedCount;
    private long brokenCount;
    private Long firstBrokenId;
    private String firstBrokenTime;
    private boolean genesisOk;
    private boolean limited;
    private String status;
    private String checkedAt;
    /** 断点明细，按日志 ID 升序，最多返回校验上限内的断点。 */
    private List<AuditChainBreakVO> breaks;
    /** 断点数量超过明细上限时为 true。 */
    private boolean breakTruncated;
    private String note;
}
