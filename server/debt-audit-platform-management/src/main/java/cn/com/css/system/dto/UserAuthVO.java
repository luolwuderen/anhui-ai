package cn.com.css.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户授权管理列表行（账号 → 角色）：待授权与已授权共用，
 * 授权人/授权时间取自最近一条授权留痕。
 */
@Data
public class UserAuthVO {

    private Long id;
    private String username;
    private String realName;
    private String deptName;
    private String roleNames;
    private String dataScope;
    private Integer status;
    private Integer protectedFlag;
    private String grantor;
    private LocalDateTime grantTime;
    private LocalDateTime createTime;
}
