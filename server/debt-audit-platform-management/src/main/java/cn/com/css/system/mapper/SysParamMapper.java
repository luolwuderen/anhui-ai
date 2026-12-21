package cn.com.css.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.common.tenant.TenantContext;
import cn.com.css.system.entity.SysParam;
import org.apache.ibatis.annotations.Param;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public interface SysParamMapper extends BaseMapper<SysParam> {

    /**
     * 按参数键批量读取（自动带当前租户条件，由租户插件追加）：
     * 当前租户未覆盖的参数项回落默认租户，保证租户下参数语义与平台一致。
     */
    default List<SysParam> selectParams(List<String> keys) {
        List<SysParam> rows = new ArrayList<>(selectParamsByKeys(keys));
        if (TenantContext.currentTenantId() == TenantContext.DEFAULT_TENANT_ID || rows.size() >= keys.size()) {
            return rows;
        }
        Set<String> found = rows.stream().map(SysParam::getParamKey).collect(Collectors.toSet());
        List<String> missing = keys.stream().filter(key -> !found.contains(key)).toList();
        if (!missing.isEmpty()) {
            rows.addAll(TenantContext.runAs(TenantContext.DEFAULT_TENANT_ID, () -> selectParamsByKeys(missing)));
        }
        return rows;
    }

    List<SysParam> selectParamsByKeys(@Param("keys") List<String> keys);
}
