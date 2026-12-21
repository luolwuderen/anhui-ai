package cn.com.css.auth;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
public class LoginUser {

    private Long userId;
    private String username;
    private String realName;
    private Long deptId;
    /** 账号归属租户，请求默认在该租户下执行 */
    private Long tenantId;
    private List<String> roles = new ArrayList<>();
    private List<String> perms = new ArrayList<>();
    /** JWT 唯一标识，用于会话与并发登录控制 */
    private String tokenId;

    public LoginUser(Long userId, String username, String realName, Long deptId,
                     List<String> roles, List<String> perms) {
        this.userId = userId;
        this.username = username;
        this.realName = realName;
        this.deptId = deptId;
        this.roles = roles;
        this.perms = perms;
    }
}
