package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

/**
 * 授权与安全工作台：授权进度、登录态势与权限分布，供安全管理员首页使用。
 */
@Data
public class SecurityWorkbenchVO {

    private long totalUsers;
    private long pendingGrantUsers;
    private int grantCompletionRate;
    private long roleCount;
    private long enabledRoleCount;
    private long monthGrantCount;
    private long weekGrantCount;
    private long failedLogin24h;
    private long lockedUsers;
    private long deniedGrant24h;
    private long successLogin7d;
    private long failedLogin7d;
    private List<WorkbenchBarVO> weeklyGrants;
    private List<WorkbenchBarVO> loginTrend;
    private List<WorkbenchKVVO> roleDistribution;
    private List<WorkbenchKVVO> scopeDistribution;
    private List<WorkbenchTodoVO> todos;
    private List<WorkbenchEventVO> recentGrants;
}
