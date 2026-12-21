package cn.com.css.system.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.common.tenant.TenantContext;
import cn.com.css.system.entity.SysDictItem;

import java.util.List;

public interface SysDictItemMapper extends BaseMapper<SysDictItem> {

    /**
     * 字典项读取（T11-12）：当前租户未维护字典时回落默认租户，
     * 保证租户下的业务枚举与平台一致，而不是整页空白。
     */
    default List<SysDictItem> selectListWithTenantFallback(Wrapper<SysDictItem> wrapper) {
        List<SysDictItem> rows = selectList(wrapper);
        if (!rows.isEmpty() || TenantContext.currentTenantId() == TenantContext.DEFAULT_TENANT_ID) {
            return rows;
        }
        return TenantContext.runAs(TenantContext.DEFAULT_TENANT_ID, () -> selectList(wrapper));
    }
}
