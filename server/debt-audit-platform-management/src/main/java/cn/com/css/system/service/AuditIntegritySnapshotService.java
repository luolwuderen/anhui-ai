package cn.com.css.system.service;

import cn.com.css.system.dto.AuditIntegritySnapshotVO;
import cn.com.css.system.dto.AuditIntegrityTrendVO;
import cn.com.css.system.dto.AuditIntegrityVO;

/**
 * 完整性校验快照：仅在显式留存时落库（页面浏览不写入），提供最近快照趋势与恶化标记。
 */
public interface AuditIntegritySnapshotService {

    /**
     * 留存一次校验快照：保存校验口径、状态与断点日志 ID，并写入审计留痕。
     */
    AuditIntegritySnapshotVO record(AuditIntegrityVO integrity);

    /**
     * 最近快照趋势：按校验时间倒序取最近 N 次，统计通过/失败并标记最近一次是否恶化。
     */
    AuditIntegrityTrendVO trend(Integer limit);
}
