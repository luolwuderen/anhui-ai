package cn.com.css.system.service;

import cn.com.css.system.dto.TenantRequest;
import cn.com.css.system.entity.SysTenant;

import java.util.List;

/**
 * 租户管理（T11-12）：租户表为平台级数据，不做行级隔离。
 */
public interface TenantService {

    List<SysTenant> list(String keyword, Integer status);

    /** 可切换租户列表：仅启用状态，供顶栏切换使用。 */
    List<SysTenant> options();

    SysTenant get(Long id);

    Long create(TenantRequest request);

    void update(Long id, TenantRequest request);

    void changeStatus(Long id, Integer status);
}
