package cn.com.css.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class UserVO {

    private Long id;
    private String username;
    private String realName;
    private Long deptId;
    private String deptName;
    private String phone;
    private Integer status;
    private Integer protectedFlag;
    private LocalDateTime lastLoginTime;
    private LocalDateTime createTime;
    private String roleNames;
    private String dataScope;
}
