package cn.com.css.system.dto;

import cn.com.css.system.entity.SysLoginLog;
import lombok.Data;

import java.util.List;

/**
 * 登录与会话联动核查：指定账号在区间内的登录结果、在线会话与来源 IP。
 */
@Data
public class AuditLoginCheckVO {

    private String username;
    private String rangeLabel;
    private long total;
    private long failed;
    private long success;
    private long activeSessionCount;
    private List<AuditSessionIpVO> sessionIps;
    private List<SysLoginLog> events;
    private String note;
}
