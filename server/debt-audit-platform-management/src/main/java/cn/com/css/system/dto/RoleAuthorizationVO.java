package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

/**
 * 角色授权管理视图（角色 → 菜单 + 数据范围 + 敏感字段标记）。
 */
@Data
public class RoleAuthorizationVO {

    private Long roleId;
    private String code;
    private String name;
    private String dataScope;
    private Integer status;
    private Integer protectedFlag;
    private Integer maskProjectAmount;
    private Integer maskPhone;
    private List<Long> menuIds;
}
