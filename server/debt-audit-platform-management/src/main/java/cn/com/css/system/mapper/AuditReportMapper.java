package cn.com.css.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.system.entity.SysAuditReport;

/**
 * 报告归档基础读写：最近报告在服务层按时间倒序限量查询。
 */
public interface AuditReportMapper extends BaseMapper<SysAuditReport> {
}
