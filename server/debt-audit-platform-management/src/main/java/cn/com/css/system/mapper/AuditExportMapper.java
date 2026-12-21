package cn.com.css.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.system.entity.SysAuditExport;

/**
 * 导出记录基础读写：最近记录在服务层按时间倒序限量查询。
 */
public interface AuditExportMapper extends BaseMapper<SysAuditExport> {
}
