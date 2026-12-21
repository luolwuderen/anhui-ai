package cn.com.css.system.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 双账号权限差异：仅左侧、仅右侧与共有三组权限点。
 */
@Data
public class UserPermissionDiffVO {

    private String leftUsername;
    private String rightUsername;
    private String leftRoleNames;
    private String rightRoleNames;
    private int leftCount;
    private int rightCount;

    /** 仅左侧账号拥有 */
    private List<UserPermItemVO> onlyLeft = new ArrayList<>();

    /** 仅右侧账号拥有 */
    private List<UserPermItemVO> onlyRight = new ArrayList<>();

    /** 两个账号共有 */
    private List<UserPermItemVO> common = new ArrayList<>();
}
