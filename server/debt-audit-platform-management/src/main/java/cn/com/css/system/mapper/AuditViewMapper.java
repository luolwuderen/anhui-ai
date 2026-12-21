package cn.com.css.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.system.entity.SysAuditView;

/**
 * 检索视图基础读写：排序与默认视图切换在服务层用条件构造器完成。
 */
public interface AuditViewMapper extends BaseMapper<SysAuditView> {
}
