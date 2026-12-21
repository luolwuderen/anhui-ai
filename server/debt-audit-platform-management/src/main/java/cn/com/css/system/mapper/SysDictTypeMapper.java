package cn.com.css.system.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.common.tenant.TenantContext;
import cn.com.css.system.entity.SysDictType;

import java.util.List;

public interface SysDictTypeMapper extends BaseMapper<SysDictType> {

    /** 字典分类读取：当前租户未维护时回落默认租户。 */
    default List<SysDictType> selectListWithTenantFallback(Wrapper<SysDictType> wrapper) {
        List<SysDictType> rows = selectList(wrapper);
        if (!rows.isEmpty() || TenantContext.currentTenantId() == TenantContext.DEFAULT_TENANT_ID) {
            return rows;
        }
        return TenantContext.runAs(TenantContext.DEFAULT_TENANT_ID, () -> selectList(wrapper));
    }
}
