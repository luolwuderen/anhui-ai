package cn.com.css.system.service;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.dto.AuditWorkbenchVO;
import cn.com.css.system.dto.SecurityWorkbenchVO;
import cn.com.css.system.dto.SystemWorkbenchVO;
import cn.com.css.system.dto.WorkbenchDayCountVO;
import cn.com.css.system.dto.WorkbenchEventVO;
import cn.com.css.system.dto.WorkbenchKVVO;
import cn.com.css.system.dto.WorkbenchReportVO;
import cn.com.css.system.entity.SysSecurityPolicy;
import cn.com.css.system.mapper.WorkbenchMapper;
import cn.com.css.system.service.impl.WorkbenchServiceImpl;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class WorkbenchServiceTest {

    @Mock
    private WorkbenchMapper workbenchMapper;

    @Mock
    private SecurityPolicyService securityPolicyService;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private WorkbenchServiceImpl workbenchService;

    @Test
    @DisplayName("系统管理工作台按真实计数聚合风险待办与近 7 日趋势")
    void shouldAggregateSystemWorkbench() {
        when(securityPolicyService.current()).thenReturn(policy(90));
        when(workbenchMapper.countUsers()).thenReturn(10L);
        when(workbenchMapper.countUsersByStatus(1)).thenReturn(6L);
        when(workbenchMapper.countUsersByStatus(9)).thenReturn(2L);
        when(workbenchMapper.countUsersByStatus(0)).thenReturn(1L);
        when(workbenchMapper.countUsersByStatus(2)).thenReturn(1L);
        when(workbenchMapper.countProtectedUsers()).thenReturn(3L);
        when(workbenchMapper.countDepts()).thenReturn(4L);
        when(workbenchMapper.countActiveDepts()).thenReturn(3L);
        when(workbenchMapper.countPasswordExpired(90)).thenReturn(2L);
        when(workbenchMapper.countLockedUsers()).thenReturn(1L);
        when(workbenchMapper.countLoginSuccessSince(any())).thenReturn(24L);
        when(workbenchMapper.countAuditSince(any())).thenReturn(12L);
        when(workbenchMapper.selectAuditDaily(any())).thenReturn(List.of(dayCount(LocalDate.now(), 5)));
        when(workbenchMapper.selectRecentSystemEvents(5)).thenReturn(List.of(event("FAIL"), event("SUCCESS")));

        SystemWorkbenchVO vo = workbenchService.system();

        assertThat(vo.getTotalUsers()).isEqualTo(10);
        assertThat(vo.getEnabledUsers()).isEqualTo(6);
        assertThat(vo.getPendingGrantUsers()).isEqualTo(2);
        assertThat(vo.getTotalDepts()).isEqualTo(4);
        assertThat(vo.getActiveDepts()).isEqualTo(3);
        assertThat(vo.getPasswordExpiredUsers()).isEqualTo(2);
        assertThat(vo.getTodayLoginCount()).isEqualTo(24);
        assertThat(vo.getTodayAuditCount()).isEqualTo(12);
        assertThat(vo.getWeeklyEvents()).hasSize(7);
        assertThat(vo.getWeeklyEvents().get(6).getNum()).isEqualTo(5);
        assertThat(vo.getTodos()).extracting("title")
                .containsExactly("待授权账号 2 个", "口令超期 2 个", "锁定账号 1 个", "停用 / 冻结账号 2 个");
        assertThat(vo.getRecentEvents().get(0).getLevel()).isEqualTo("err");
        assertThat(vo.getServices()).hasSize(6);
        assertThat(vo.getResources()).hasSize(4);
    }

    @Test
    @DisplayName("系统管理工作台无风险事项时待办为空")
    void shouldReturnEmptyTodosWhenNoRisk() {
        when(securityPolicyService.current()).thenReturn(policy(90));

        SystemWorkbenchVO vo = workbenchService.system();

        assertThat(vo.getTodos()).isEmpty();
        assertThat(vo.getWeeklyEvents()).hasSize(7);
        assertThat(vo.getWeeklyEvents()).allMatch(bar -> bar.getNum() == 0);
    }

    @Test
    @DisplayName("授权与安全工作台计算授权完成度并归一权限分布")
    void shouldAggregateSecurityWorkbench() {
        when(securityPolicyService.current()).thenReturn(policy(60));
        when(workbenchMapper.countUsers()).thenReturn(4L);
        when(workbenchMapper.countUsersByStatus(9)).thenReturn(1L);
        when(workbenchMapper.countRoles()).thenReturn(5L);
        when(workbenchMapper.countEnabledRoles()).thenReturn(4L);
        when(workbenchMapper.countGrantsSince(any())).thenReturn(12L);
        when(workbenchMapper.countPasswordExpired(60)).thenReturn(2L);
        when(workbenchMapper.countLoginFailSince(any())).thenReturn(3L);
        when(workbenchMapper.countLockedUsers()).thenReturn(1L);
        when(workbenchMapper.countAuditFailByModuleSince(eq("用户授权"), any())).thenReturn(1L);
        when(workbenchMapper.selectLoginDaily(any())).thenReturn(List.of(dayCount(LocalDate.now(), 8, 2)));
        when(workbenchMapper.selectGrantDaily(any())).thenReturn(List.of(dayCount(LocalDate.now(), 6, 0)));
        when(workbenchMapper.selectRoleDistribution())
                .thenReturn(List.of(kv("系统管理员", 3), kv("财政人员", 1)));
        when(workbenchMapper.selectScopeDistribution())
                .thenReturn(List.of(kv("ALL", 3), kv("DEPT", 1)));
        when(workbenchMapper.selectRecentGrantEvents(6)).thenReturn(List.of(event("FAIL")));

        SecurityWorkbenchVO vo = workbenchService.security();

        assertThat(vo.getGrantCompletionRate()).isEqualTo(75);
        assertThat(vo.getMonthGrantCount()).isEqualTo(12);
        assertThat(vo.getWeekGrantCount()).isEqualTo(12);
        assertThat(vo.getSuccessLogin7d()).isEqualTo(8);
        assertThat(vo.getFailedLogin7d()).isEqualTo(2);
        assertThat(vo.getWeeklyGrants().get(6).getNum()).isEqualTo(6);
        assertThat(vo.getRoleDistribution()).extracting("percent").containsExactly(100, 33);
        assertThat(vo.getScopeDistribution()).extracting("name").containsExactly("全省", "本部门");
        assertThat(vo.getTodos()).hasSize(4);
        assertThat(vo.getRecentGrants().get(0).getLevel()).isEqualTo("err");
    }

    @Test
    @DisplayName("审计工作台按今日口径统计结果分布与核查待办")
    void shouldAggregateAuditWorkbench() {
        when(workbenchMapper.countAuditSince(any())).thenReturn(20L);
        when(workbenchMapper.countAuditResultSince(eq("SUCCESS"), any())).thenReturn(18L);
        when(workbenchMapper.countAuditResultSince(eq("FAIL"), any())).thenReturn(2L);
        when(workbenchMapper.countLoginSuccessSince(any())).thenReturn(15L);
        when(workbenchMapper.countLoginFailSince(any())).thenReturn(1L);
        when(workbenchMapper.countAuditModulesSince(any())).thenReturn(6L);
        when(workbenchMapper.countAuditExportSince(any())).thenReturn(2L);
        when(workbenchMapper.countAuditFailByModuleSince(eq("用户授权"), any())).thenReturn(1L);
        when(workbenchMapper.selectModuleStats(any(), eq(8)))
                .thenReturn(List.of(kv("用户管理", 10), kv("角色管理", 5)));
        when(workbenchMapper.selectOperatorTop(any(), eq(9))).thenReturn(List.of(kv("admin", 12)));
        when(workbenchMapper.selectRecentAuditEvents(6)).thenReturn(List.of(event("SUCCESS")));
        when(workbenchMapper.selectAuditDailyWithFail(any())).thenReturn(List.of(dayCount(LocalDate.now(), 7, 2)));

        AuditWorkbenchVO vo = workbenchService.audit();

        assertThat(vo.getTodayLogCount()).isEqualTo(20);
        assertThat(vo.getTodaySuccessCount()).isEqualTo(18);
        assertThat(vo.getTodayFailCount()).isEqualTo(2);
        assertThat(vo.getTodayModuleCount()).isEqualTo(6);
        assertThat(vo.getTodayExportCount()).isEqualTo(2);
        assertThat(vo.getWeeklyLogs()).hasSize(7);
        assertThat(vo.getWeeklyLogs().get(6).getNum()).isEqualTo(7);
        assertThat(vo.getWeeklyLogs().get(6).getExtra()).isEqualTo(2);
        assertThat(vo.getResultStats()).extracting("num").containsExactly(18L, 2L);
        assertThat(vo.getResultStats()).extracting("percent").containsExactly(90, 10);
        assertThat(vo.getModuleStats()).extracting("percent").containsExactly(100, 50);
        assertThat(vo.getOperatorTop()).extracting("name").containsExactly("admin");
        assertThat(vo.getTodos()).hasSize(4);
        assertThat(vo.getRecentEvents()).hasSize(1);
    }

    @Test
    @DisplayName("工作台摘要按角色口径生成自包含 HTML 并写入审计留痕")
    void shouldGenerateWorkbenchReport() {
        when(workbenchMapper.selectAuditDailyWithFail(any())).thenReturn(List.of(dayCount(LocalDate.now(), 7, 2)));

        WorkbenchReportVO vo = workbenchService.report("audit");

        assertThat(vo.getType()).isEqualTo("audit");
        assertThat(vo.getTitle()).isEqualTo("审计工作台摘要");
        assertThat(vo.getHtml()).contains("<!DOCTYPE html>", "审计工作台摘要", "近 7 日日志趋势", "待办与核查");
        assertThat(vo.getRangeLabel()).contains("当日口径");
        verify(auditService).record(eq("首页工作台"), eq("生成工作台摘要"), eq("sys_audit_log"),
                eq("SUCCESS"), anyString());
    }

    @Test
    @DisplayName("系统管理工作台摘要包含账号口径与近 7 日操作审计")
    void shouldGenerateSystemReportHtml() {
        when(securityPolicyService.current()).thenReturn(policy(90));

        WorkbenchReportVO vo = workbenchService.report("system");

        assertThat(vo.getTitle()).isEqualTo("系统管理工作台摘要");
        assertThat(vo.getHtml()).contains("账号与部门概览", "近 7 日操作审计", "资源占用");
        verify(auditService).record(eq("首页工作台"), eq("生成工作台摘要"), eq("sys_audit_log"),
                eq("SUCCESS"), anyString());
    }

    @Test
    @DisplayName("工作台摘要类型不支持时拒绝生成")
    void shouldRejectUnknownReportType() {
        assertThatThrownBy(() -> workbenchService.report("biz")).isInstanceOf(BizException.class);
    }

    private SysSecurityPolicy policy(int expireDays) {
        SysSecurityPolicy policy = new SysSecurityPolicy();
        policy.setPasswordExpireDays(expireDays);
        return policy;
    }

    private WorkbenchDayCountVO dayCount(LocalDate day, long num) {
        return dayCount(day, num, 0);
    }

    private WorkbenchDayCountVO dayCount(LocalDate day, long num, long extra) {
        WorkbenchDayCountVO vo = new WorkbenchDayCountVO();
        vo.setDay(day);
        vo.setNum(num);
        vo.setExtra(extra);
        return vo;
    }

    private WorkbenchKVVO kv(String name, long num) {
        WorkbenchKVVO vo = new WorkbenchKVVO();
        vo.setName(name);
        vo.setNum(num);
        return vo;
    }

    private WorkbenchEventVO event(String result) {
        WorkbenchEventVO vo = new WorkbenchEventVO();
        vo.setResult(result);
        return vo;
    }
}
