package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

/**
 * 系统管理工作台：账号、部门、口令与运行时状态，供系统管理员首页使用。
 */
@Data
public class SystemWorkbenchVO {

    private long totalUsers;
    private long enabledUsers;
    private long pendingGrantUsers;
    private long disabledUsers;
    private long frozenUsers;
    private long protectedUsers;
    private long totalDepts;
    private long activeDepts;
    private long passwordExpiredUsers;
    private long lockedUsers;
    private long todayLoginCount;
    private long todayAuditCount;
    private List<WorkbenchBarVO> weeklyEvents;
    private List<WorkbenchServiceVO> services;
    private List<WorkbenchMetricVO> resources;
    private List<WorkbenchTodoVO> todos;
    private List<WorkbenchEventVO> recentEvents;
}
