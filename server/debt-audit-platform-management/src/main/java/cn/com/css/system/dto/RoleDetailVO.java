package cn.com.css.system.dto;

import cn.com.css.system.entity.SysGrantLog;
import cn.com.css.system.entity.SysRole;
import lombok.Data;

import java.util.List;

@Data
public class RoleDetailVO {

    private SysRole role;
    private long memberCount;
    private long menuCount;
    private List<SysGrantLog> grants;
}
