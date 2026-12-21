package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

/**
 * 审计工作台：操作日志的规模、结果、操作人与核查待办，供审计管理员首页使用。
 */
@Data
public class AuditWorkbenchVO {

    private long todayLogCount;
    private long todaySuccessCount;
    private long todayFailCount;
    private long todayLoginCount;
    private long todayFailedLoginCount;
    private long todayModuleCount;
    private long todayExportCount;
    private List<WorkbenchBarVO> weeklyLogs;
    private List<WorkbenchKVVO> moduleStats;
    private List<WorkbenchKVVO> resultStats;
    private List<WorkbenchKVVO> operatorTop;
    private List<WorkbenchTodoVO> todos;
    private List<WorkbenchEventVO> recentEvents;
}
