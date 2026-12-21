package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

@Data
public class LoginResponse {

    private String token;
    private UserInfo user;
    private List<String> roles;
    private List<String> roleNames;
    private List<String> perms;
    /** 登录后必须先修改口令（首次登录或口令过期） */
    private boolean mustChangePassword;
    /** 口令剩余有效天数，-1 表示长期有效 */
    private long passwordExpireDays;
    /** 账号归属租户 */
    private Long tenantId;

    @Data
    public static class UserInfo {
        private Long id;
        private String username;
        private String realName;
        private Long deptId;
        private String deptName;
    }
}
