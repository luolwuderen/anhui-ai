package cn.com.css.system.service;

import cn.com.css.system.dto.MenuPermAuditVO;

/**
 * 权限点对账：扫描接口 @PreAuthorize 声明的权限，与菜单表配置的权限标识比对。
 */
public interface MenuPermAuditService {

    MenuPermAuditVO audit();
}
