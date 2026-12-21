package cn.com.css.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.system.entity.SysAuditDisposal;

/**
 * 对象核查处置基础读写：按模块 + 操作对象唯一，服务层负责状态校验与审计留痕。
 */
public interface AuditDisposalMapper extends BaseMapper<SysAuditDisposal> {
}
