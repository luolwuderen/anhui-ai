package cn.com.css.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.system.entity.SysAuditIntegritySnapshot;

/**
 * 完整性校验快照基础读写：趋势按校验时间倒序限量查询。
 */
public interface AuditIntegritySnapshotMapper extends BaseMapper<SysAuditIntegritySnapshot> {
}
