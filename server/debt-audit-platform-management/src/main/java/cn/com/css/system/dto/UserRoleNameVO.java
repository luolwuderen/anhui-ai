package cn.com.css.system.dto;

import lombok.Data;

/**
 * 用户角色名称：操作日志按操作人补齐角色列。
 */
@Data
public class UserRoleNameVO {

    private Long userId;
    private String roleName;
}
