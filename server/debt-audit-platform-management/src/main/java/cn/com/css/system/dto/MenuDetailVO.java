package cn.com.css.system.dto;

import cn.com.css.system.entity.SysRole;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 菜单详情：完整字段 + 层级路径 + 角色引用影响面，用于删除、停用前的评估。
 */
@Data
public class MenuDetailVO {

    private Long id;
    private Long parentId;
    private String name;
    private String type;
    private String path;
    private String component;
    private String perm;
    private String icon;
    private Integer sort;
    private Integer visible;
    private Integer status;
    /** 从根到父的层级路径，顶级菜单为空 */
    private String parentPath;
    /** 已授权该菜单的角色 */
    private List<SysRole> roles = new ArrayList<>();
    /** 受这些角色影响的账号数（去重） */
    private long userCount;
}
