package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

@Data
public class MenuPermAuditVO {

    /** 接口已声明但菜单未配置的权限点 */
    private List<String> missingInMenu;

    /** 菜单已配置但接口未使用的权限点 */
    private List<String> unusedInMenu;
}
