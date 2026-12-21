package cn.com.css.biz.dto;

import lombok.Data;

/**
 * 项目成员视图。
 */
@Data
public class ProjectMemberVO {

    private Long userId;
    private String username;
    private String realName;
    /** OWNER 负责人 / HANDLER 经办人 */
    private String memberRole;
}
