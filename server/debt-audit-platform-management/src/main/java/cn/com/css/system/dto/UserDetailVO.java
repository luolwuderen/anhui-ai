package cn.com.css.system.dto;

import cn.com.css.system.entity.SysGrantLog;
import cn.com.css.system.entity.SysLoginLog;
import lombok.Data;

import java.util.List;

@Data
public class UserDetailVO {

    private UserVO user;
    private UserSecurityVO security;
    private List<SysGrantLog> grants;
    private List<SysLoginLog> logins;
}
