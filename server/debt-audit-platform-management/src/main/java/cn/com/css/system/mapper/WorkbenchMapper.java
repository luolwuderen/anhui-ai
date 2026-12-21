package cn.com.css.system.mapper;

import cn.com.css.system.dto.WorkbenchDayCountVO;
import cn.com.css.system.dto.WorkbenchEventVO;
import cn.com.css.system.dto.WorkbenchKVVO;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 三员首页工作台聚合查询：只读统计 sys_user / sys_role / sys_dept / sys_login_log / sys_audit_log / sys_grant_log。
 */
public interface WorkbenchMapper {

    int ping();

    long countUsers();

    long countUsersByStatus(@Param("status") int status);

    long countProtectedUsers();

    long countDepts();

    long countActiveDepts();

    long countRoles();

    long countEnabledRoles();

    long countPasswordExpired(@Param("days") int days);

    long countLockedUsers();

    long countLoginSuccessSince(@Param("since") LocalDateTime since);

    long countLoginFailSince(@Param("since") LocalDateTime since);

    long countAuditSince(@Param("since") LocalDateTime since);

    long countAuditResultSince(@Param("result") String result, @Param("since") LocalDateTime since);

    long countAuditModulesSince(@Param("since") LocalDateTime since);

    long countAuditExportSince(@Param("since") LocalDateTime since);

    long countAuditFailByModuleSince(@Param("module") String module, @Param("since") LocalDateTime since);

    long countGrantsSince(@Param("since") LocalDateTime since);

    List<WorkbenchDayCountVO> selectAuditDaily(@Param("since") LocalDateTime since);

    List<WorkbenchDayCountVO> selectAuditDailyWithFail(@Param("since") LocalDateTime since);

    List<WorkbenchDayCountVO> selectLoginDaily(@Param("since") LocalDateTime since);

    List<WorkbenchDayCountVO> selectGrantDaily(@Param("since") LocalDateTime since);

    List<WorkbenchKVVO> selectRoleDistribution();

    List<WorkbenchKVVO> selectScopeDistribution();

    List<WorkbenchKVVO> selectModuleStats(@Param("since") LocalDateTime since, @Param("limit") int limit);

    List<WorkbenchKVVO> selectOperatorTop(@Param("since") LocalDateTime since, @Param("limit") int limit);

    List<WorkbenchEventVO> selectRecentAuditEvents(@Param("limit") int limit);

    List<WorkbenchEventVO> selectRecentGrantEvents(@Param("limit") int limit);

    List<WorkbenchEventVO> selectRecentSystemEvents(@Param("limit") int limit);
}
