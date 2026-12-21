package cn.com.css.system.dto;

import lombok.Data;

/**
 * 用户权限点：来源菜单与所属模块，用于权限全景分组展示。
 */
@Data
public class UserPermItemVO {

    private String perm;
    private String menuName;
    private String module;
}
