package cn.com.css.system.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 用户权限全景：角色、数据范围与按模块归集的权限点。
 */
@Data
public class UserPermissionVO {

    private String roleNames;
    private String dataScope;
    private List<UserPermItemVO> items = new ArrayList<>();
}
