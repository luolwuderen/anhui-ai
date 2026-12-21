package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

/**
 * 角色授权保存请求：菜单授权 + 数据范围 + 敏感字段脱敏标记。
 */
@Data
public class RoleAuthorizationRequest {

    private List<Long> menuIds;
    private String dataScope;
    private Integer maskProjectAmount;
    private Integer maskPhone;
}
