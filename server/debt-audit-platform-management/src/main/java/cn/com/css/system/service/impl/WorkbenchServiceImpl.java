package cn.com.css.system.service.impl;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.dto.AuditWorkbenchVO;
import cn.com.css.system.dto.SecurityWorkbenchVO;
import cn.com.css.system.dto.SystemWorkbenchVO;
import cn.com.css.system.dto.WorkbenchBarVO;
import cn.com.css.system.dto.WorkbenchDayCountVO;
import cn.com.css.system.dto.WorkbenchEventVO;
import cn.com.css.system.dto.WorkbenchKVVO;
import cn.com.css.system.dto.WorkbenchMetricVO;
import cn.com.css.system.dto.WorkbenchReportVO;
import cn.com.css.system.dto.WorkbenchServiceVO;
import cn.com.css.system.dto.WorkbenchTodoVO;
import cn.com.css.system.entity.SysSecurityPolicy;
import cn.com.css.system.mapper.WorkbenchMapper;
import cn.com.css.system.service.SecurityPolicyService;
import cn.com.css.system.service.WorkbenchService;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * {@link WorkbenchService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class WorkbenchServiceImpl implements WorkbenchService {

    private static final int TREND_DAYS = 7;
    private static final int DEFAULT_PASSWORD_EXPIRE_DAYS = 90;
    private static final int DB_BUDGET_MS = 300;
    private static final DateTimeFormatter REPORT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter EVENT_TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm");

    private final WorkbenchMapper workbenchMapper;
    private final SecurityPolicyService securityPolicyService;
    private final AuditService auditService;

    @Override
    public SystemWorkbenchVO system() {
        LocalDate today = LocalDate.now();
        LocalDateTime todayStart = today.atStartOfDay();
        LocalDateTime weekStart = today.minusDays(TREND_DAYS - 1L).atStartOfDay();
        int expireDays = passwordExpireDays();

        long pending = workbenchMapper.countUsersByStatus(9);
        long disabled = workbenchMapper.countUsersByStatus(0);
        long frozen = workbenchMapper.countUsersByStatus(2);
        long expired = workbenchMapper.countPasswordExpired(expireDays);
        long locked = workbenchMapper.countLockedUsers();
        long todayLogin = workbenchMapper.countLoginSuccessSince(todayStart);
        long todayAudit = workbenchMapper.countAuditSince(todayStart);
        int dbLatency = pingMillis();

        SystemWorkbenchVO vo = new SystemWorkbenchVO();
        vo.setTotalUsers(workbenchMapper.countUsers());
        vo.setEnabledUsers(workbenchMapper.countUsersByStatus(1));
        vo.setPendingGrantUsers(pending);
        vo.setDisabledUsers(disabled);
        vo.setFrozenUsers(frozen);
        vo.setProtectedUsers(workbenchMapper.countProtectedUsers());
        vo.setTotalDepts(workbenchMapper.countDepts());
        vo.setActiveDepts(workbenchMapper.countActiveDepts());
        vo.setPasswordExpiredUsers(expired);
        vo.setLockedUsers(locked);
        vo.setTodayLoginCount(todayLogin);
        vo.setTodayAuditCount(todayAudit);
        vo.setWeeklyEvents(bars(workbenchMapper.selectAuditDaily(weekStart)));
        vo.setServices(services(dbLatency, todayLogin, todayAudit));
        vo.setResources(resources(dbLatency));
        vo.setTodos(systemTodos(pending, expired, locked, disabled + frozen, expireDays));
        vo.setRecentEvents(levels(workbenchMapper.selectRecentSystemEvents(5)));
        return vo;
    }

    @Override
    public SecurityWorkbenchVO security() {
        LocalDate today = LocalDate.now();
        LocalDateTime weekStart = today.minusDays(TREND_DAYS - 1L).atStartOfDay();
        LocalDateTime monthStart = today.withDayOfMonth(1).atStartOfDay();
        LocalDateTime dayAgo = LocalDateTime.now().minusHours(24);

        long total = workbenchMapper.countUsers();
        long pending = workbenchMapper.countUsersByStatus(9);
        long expired = workbenchMapper.countPasswordExpired(passwordExpireDays());
        long failedLogin = workbenchMapper.countLoginFailSince(dayAgo);
        long locked = workbenchMapper.countLockedUsers();
        long denied = workbenchMapper.countAuditFailByModuleSince("用户授权", dayAgo);

        List<WorkbenchBarVO> loginTrend = bars(workbenchMapper.selectLoginDaily(weekStart));
        long success7d = loginTrend.stream().mapToLong(WorkbenchBarVO::getNum).sum();
        long failed7d = loginTrend.stream().mapToLong(WorkbenchBarVO::getExtra).sum();

        SecurityWorkbenchVO vo = new SecurityWorkbenchVO();
        vo.setTotalUsers(total);
        vo.setPendingGrantUsers(pending);
        vo.setGrantCompletionRate(percent(total - pending, total));
        vo.setRoleCount(workbenchMapper.countRoles());
        vo.setEnabledRoleCount(workbenchMapper.countEnabledRoles());
        vo.setMonthGrantCount(workbenchMapper.countGrantsSince(monthStart));
        vo.setWeekGrantCount(workbenchMapper.countGrantsSince(weekStart));
        vo.setFailedLogin24h(failedLogin);
        vo.setLockedUsers(locked);
        vo.setDeniedGrant24h(denied);
        vo.setSuccessLogin7d(success7d);
        vo.setFailedLogin7d(failed7d);
        vo.setWeeklyGrants(bars(workbenchMapper.selectGrantDaily(weekStart)));
        vo.setLoginTrend(loginTrend);
        vo.setRoleDistribution(percentify(workbenchMapper.selectRoleDistribution(), null));
        vo.setScopeDistribution(percentify(workbenchMapper.selectScopeDistribution(), this::scopeLabel));
        vo.setTodos(securityTodos(pending, expired, failedLogin, denied));
        vo.setRecentGrants(levels(workbenchMapper.selectRecentGrantEvents(6)));
        return vo;
    }

    @Override
    public AuditWorkbenchVO audit() {
        LocalDate today = LocalDate.now();
        LocalDateTime todayStart = today.atStartOfDay();
        LocalDateTime weekStart = today.minusDays(TREND_DAYS - 1L).atStartOfDay();
        long total = workbenchMapper.countAuditSince(todayStart);
        long success = workbenchMapper.countAuditResultSince("SUCCESS", todayStart);
        long fail = workbenchMapper.countAuditResultSince("FAIL", todayStart);
        long login = workbenchMapper.countLoginSuccessSince(todayStart);
        long loginFail = workbenchMapper.countLoginFailSince(todayStart);
        long modules = workbenchMapper.countAuditModulesSince(todayStart);
        long exports = workbenchMapper.countAuditExportSince(todayStart);
        long denied = workbenchMapper.countAuditFailByModuleSince("用户授权", todayStart);

        AuditWorkbenchVO vo = new AuditWorkbenchVO();
        vo.setTodayLogCount(total);
        vo.setTodaySuccessCount(success);
        vo.setTodayFailCount(fail);
        vo.setTodayLoginCount(login);
        vo.setTodayFailedLoginCount(loginFail);
        vo.setTodayModuleCount(modules);
        vo.setTodayExportCount(exports);
        vo.setWeeklyLogs(bars(workbenchMapper.selectAuditDailyWithFail(weekStart)));
        vo.setModuleStats(percentify(workbenchMapper.selectModuleStats(todayStart, 8), null));
        vo.setResultStats(resultStats(success, fail, total));
        vo.setOperatorTop(percentify(workbenchMapper.selectOperatorTop(todayStart, 9), null));
        vo.setTodos(auditTodos(fail, loginFail, exports, denied));
        vo.setRecentEvents(levels(workbenchMapper.selectRecentAuditEvents(6)));
        return vo;
    }

    @Override
    public WorkbenchReportVO report(String type) {
        String key = type == null ? "" : type.trim().toLowerCase(Locale.ROOT);
        String generatedAt = LocalDateTime.now().format(REPORT_TIME);

        WorkbenchReportVO vo = new WorkbenchReportVO();
        vo.setType(key);
        vo.setGeneratedAt(generatedAt);
        switch (key) {
            case "system" -> {
                vo.setTitle("系统管理工作台摘要");
                vo.setRangeLabel("生成时点实时采集 · 近 7 日操作审计");
                vo.setHtml(systemReportHtml(system(), generatedAt));
            }
            case "security" -> {
                vo.setTitle("授权与安全工作台摘要");
                vo.setRangeLabel("生成时点实时采集 · 近 7 日授权与登录");
                vo.setHtml(securityReportHtml(security(), generatedAt));
            }
            case "audit" -> {
                vo.setTitle("审计工作台摘要");
                vo.setRangeLabel(LocalDate.now() + " 当日口径 · 近 7 日日志趋势");
                vo.setHtml(auditReportHtml(audit(), generatedAt));
            }
            default -> throw new BizException("工作台摘要类型不支持");
        }
        auditService.record("首页工作台", "生成工作台摘要", "sys_audit_log", "SUCCESS",
                "摘要类型：" + vo.getTitle() + "；生成时间：" + generatedAt);
        return vo;
    }

    private String systemReportHtml(SystemWorkbenchVO data, String generatedAt) {
        StringBuilder html = reportHead("系统管理工作台摘要",
                "数据来源 sys_user / sys_dept / sys_login_log / sys_audit_log · 生成时间 " + generatedAt);
        html.append("<h2>一、账号与部门概览</h2><div class=\"kpis\">");
        kpi(html, "账号总数", data.getTotalUsers());
        kpi(html, "启用账号", data.getEnabledUsers());
        kpi(html, "待授权账号", data.getPendingGrantUsers());
        kpi(html, "口令超期", data.getPasswordExpiredUsers());
        kpi(html, "锁定账号", data.getLockedUsers());
        kpi(html, "三员受保护", data.getProtectedUsers());
        kpi(html, "接入部门", data.getTotalDepts());
        kpi(html, "启用部门", data.getActiveDepts());
        html.append("</div>");

        html.append("<h2>二、近 7 日操作审计</h2>");
        barTable(html, data.getWeeklyEvents(), "审计事件");
        html.append("<h2>三、系统服务</h2>");
        serviceTable(html, data.getServices());
        html.append("<h2>四、资源占用</h2>");
        metricTable(html, data.getResources());
        html.append("<h2>五、待办清单</h2>");
        todoTable(html, data.getTodos());
        html.append(reportFoot("账号状态取 sys_user.status，部门取 sys_dept；运行时资源在生成摘要时实时采样。"));
        return html.toString();
    }

    private String securityReportHtml(SecurityWorkbenchVO data, String generatedAt) {
        StringBuilder html = reportHead("授权与安全工作台摘要",
                "数据来源 sys_user / sys_role / sys_grant_log / sys_login_log · 生成时间 " + generatedAt);
        html.append("<h2>一、授权进度</h2><div class=\"kpis\">");
        kpi(html, "账号总数", data.getTotalUsers());
        kpi(html, "待授权账号", data.getPendingGrantUsers());
        kpi(html, "授权完成度", data.getGrantCompletionRate() + "%");
        kpi(html, "角色数量", data.getRoleCount());
        kpi(html, "启用角色", data.getEnabledRoleCount());
        kpi(html, "本月授权", data.getMonthGrantCount());
        kpi(html, "近 7 日授权", data.getWeekGrantCount());
        kpi(html, "24 小时失败登录", data.getFailedLogin24h());
        html.append("</div>");

        html.append("<h2>二、近 7 日授权与登录态势</h2>");
        Map<String, WorkbenchBarVO> loginByDay = barIndex(data.getLoginTrend());
        html.append("<table><thead><tr><th>日期</th><th>授权次数</th><th>成功登录</th><th>失败登录</th></tr></thead><tbody>");
        for (WorkbenchBarVO grant : safe(data.getWeeklyGrants())) {
            WorkbenchBarVO login = loginByDay.get(grant.getLabel());
            html.append("<tr><td>").append(escapeHtml(grant.getLabel())).append("</td><td>")
                    .append(grant.getNum()).append("</td><td>").append(login == null ? 0 : login.getNum())
                    .append("</td><td>").append(login == null ? 0 : login.getExtra()).append("</td></tr>");
        }
        html.append("</tbody></table><div class=\"note\">近 7 日成功登录 ").append(data.getSuccessLogin7d())
                .append(" 次，失败登录 ").append(data.getFailedLogin7d()).append(" 次。</div>");

        html.append("<h2>三、权限与数据范围分布</h2>");
        kvTable(html, "角色", data.getRoleDistribution());
        kvTable(html, "数据范围", data.getScopeDistribution());
        html.append("<h2>四、待办清单</h2>");
        todoTable(html, data.getTodos());
        html.append(reportFoot("授权次数取 sys_grant_log；登录态势合并本地认证与统一身份认证，按自然日补零。"));
        return html.toString();
    }

    private String auditReportHtml(AuditWorkbenchVO data, String generatedAt) {
        StringBuilder html = reportHead("审计工作台摘要",
                "数据来源 sys_audit_log / sys_login_log · 生成时间 " + generatedAt);
        html.append("<h2>一、今日规模</h2><div class=\"kpis\">");
        kpi(html, "日志总数", data.getTodayLogCount());
        kpi(html, "成功操作", data.getTodaySuccessCount());
        kpi(html, "失败操作", data.getTodayFailCount());
        kpi(html, "成功登录", data.getTodayLoginCount());
        kpi(html, "失败登录", data.getTodayFailedLoginCount());
        kpi(html, "行为域", data.getTodayModuleCount());
        kpi(html, "导出操作", data.getTodayExportCount());
        html.append("</div>");

        html.append("<h2>二、近 7 日日志趋势</h2>");
        barTable(html, data.getWeeklyLogs(), "日志总数");
        html.append("<h2>三、操作域与操作人 TOP</h2>");
        kvTable(html, "操作域", data.getModuleStats());
        kvTable(html, "操作人", data.getOperatorTop());
        html.append("<h2>四、待办与核查</h2>");
        todoTable(html, data.getTodos());
        html.append(reportFoot("日志表仅追加写入、禁止修改删除，每条记录带前一哈希形成校验链；摘要按生成时点实时聚合。"));
        return html.toString();
    }

    private StringBuilder reportHead(String title, String meta) {
        return new StringBuilder(2048)
                .append("<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"UTF-8\">")
                .append("<title>").append(escapeHtml(title)).append("</title><style>")
                .append("body{font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',sans-serif;margin:0;padding:28px;background:#f5f7fb;color:#1f2937;}")
                .append(".sheet{max-width:900px;margin:0 auto;background:#fff;border-radius:12px;padding:26px 30px;box-shadow:0 2px 10px rgba(16,24,40,.08);}")
                .append("h1{font-size:22px;margin:0 0 6px}h2{font-size:15px;margin:24px 0 10px;padding-left:8px;border-left:3px solid #2e7fc4}")
                .append(".meta{font-size:12px;color:#6b7280}")
                .append(".kpis{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:10px;margin-top:14px}")
                .append(".kpi{background:#f7fafd;border-radius:8px;padding:10px 12px}")
                .append(".kpi b{display:block;font-size:20px;color:#155f8c;font-variant-numeric:tabular-nums}")
                .append(".kpi span{font-size:11px;color:#8a97a6}")
                .append("table{width:100%;border-collapse:collapse;font-size:12.5px;margin-bottom:8px}")
                .append("th,td{border-bottom:1px solid #eef2f7;padding:6px 8px;text-align:left}")
                .append("th{color:#6b7280;font-weight:500;background:#fafcff}")
                .append(".note{margin-top:16px;font-size:11.5px;color:#8a97a6;line-height:1.8}")
                .append("</style></head><body><div class=\"sheet\">")
                .append("<h1>").append(escapeHtml(title)).append("</h1><div class=\"meta\">")
                .append(escapeHtml(meta)).append("</div>");
    }

    private String reportFoot(String note) {
        return "<div class=\"note\">" + escapeHtml(note) + "</div></div></body></html>";
    }

    private void kpi(StringBuilder html, String label, long value) {
        html.append("<div class=\"kpi\"><b>").append(value).append("</b><span>")
                .append(escapeHtml(label)).append("</span></div>");
    }

    private void kpi(StringBuilder html, String label, String value) {
        html.append("<div class=\"kpi\"><b>").append(escapeHtml(value)).append("</b><span>")
                .append(escapeHtml(label)).append("</span></div>");
    }

    private void barTable(StringBuilder html, List<WorkbenchBarVO> rows, String numLabel) {
        html.append("<table><thead><tr><th>日期</th><th>").append(escapeHtml(numLabel))
                .append("</th><th>失败数</th></tr></thead><tbody>");
        if (rows == null || rows.isEmpty()) {
            html.append("<tr><td colspan=\"3\">无数据</td></tr>");
        } else {
            for (WorkbenchBarVO bar : rows) {
                html.append("<tr><td>").append(escapeHtml(bar.getLabel())).append("</td><td>")
                        .append(bar.getNum()).append("</td><td>").append(bar.getExtra()).append("</td></tr>");
            }
        }
        html.append("</tbody></table>");
    }

    private void serviceTable(StringBuilder html, List<WorkbenchServiceVO> rows) {
        html.append("<table><thead><tr><th>服务项</th><th>状态</th><th>详情</th></tr></thead><tbody>");
        if (rows == null || rows.isEmpty()) {
            html.append("<tr><td colspan=\"3\">无数据</td></tr>");
        } else {
            for (WorkbenchServiceVO row : rows) {
                html.append("<tr><td>").append(escapeHtml(row.getName())).append("</td><td>")
                        .append(escapeHtml(statusLabel(row.getStatus()))).append("</td><td>")
                        .append(escapeHtml(row.getDetail())).append("</td></tr>");
            }
        }
        html.append("</tbody></table>");
    }

    private void metricTable(StringBuilder html, List<WorkbenchMetricVO> rows) {
        html.append("<table><thead><tr><th>资源项</th><th>占用</th><th>说明</th></tr></thead><tbody>");
        if (rows == null || rows.isEmpty()) {
            html.append("<tr><td colspan=\"3\">无数据</td></tr>");
        } else {
            for (WorkbenchMetricVO row : rows) {
                html.append("<tr><td>").append(escapeHtml(row.getName())).append("</td><td>")
                        .append(escapeHtml(row.getValue())).append("</td><td>")
                        .append(escapeHtml(row.getHint())).append("</td></tr>");
            }
        }
        html.append("</tbody></table>");
    }

    private void kvTable(StringBuilder html, String label, List<WorkbenchKVVO> rows) {
        html.append("<table><thead><tr><th>").append(escapeHtml(label))
                .append("</th><th>数量</th><th>占比</th></tr></thead><tbody>");
        if (rows == null || rows.isEmpty()) {
            html.append("<tr><td colspan=\"3\">无数据</td></tr>");
        } else {
            for (WorkbenchKVVO row : rows) {
                html.append("<tr><td>").append(escapeHtml(row.getName())).append("</td><td>")
                        .append(row.getNum()).append("</td><td>").append(row.getPercent()).append("%</td></tr>");
            }
        }
        html.append("</tbody></table>");
    }

    private void todoTable(StringBuilder html, List<WorkbenchTodoVO> rows) {
        html.append("<table><thead><tr><th>事项</th><th>数量</th><th>处理建议</th></tr></thead><tbody>");
        if (rows == null || rows.isEmpty()) {
            html.append("<tr><td colspan=\"3\">暂无需要人工处理的事项</td></tr>");
        } else {
            for (WorkbenchTodoVO row : rows) {
                html.append("<tr><td>").append(escapeHtml(row.getTitle())).append("</td><td>")
                        .append(row.getCount()).append("</td><td>").append(escapeHtml(row.getHint())).append("</td></tr>");
            }
        }
        html.append("</tbody></table>");
    }

    private Map<String, WorkbenchBarVO> barIndex(List<WorkbenchBarVO> rows) {
        Map<String, WorkbenchBarVO> index = new HashMap<>();
        for (WorkbenchBarVO row : safe(rows)) {
            index.put(row.getLabel(), row);
        }
        return index;
    }

    private <T> List<T> safe(List<T> rows) {
        return rows == null ? new ArrayList<>() : rows;
    }

    private String statusLabel(String status) {
        if ("ok".equals(status)) {
            return "正常";
        }
        if ("err".equals(status)) {
            return "异常";
        }
        return "关注";
    }

    private String escapeHtml(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private int passwordExpireDays() {
        SysSecurityPolicy policy = securityPolicyService.current();
        Integer days = policy.getPasswordExpireDays();
        return days == null || days <= 0 ? DEFAULT_PASSWORD_EXPIRE_DAYS : days;
    }

    private int pingMillis() {
        long start = System.nanoTime();
        workbenchMapper.ping();
        return (int) Math.round((System.nanoTime() - start) / 1_000_000.0);
    }

    private List<WorkbenchServiceVO> services(int dbLatency, long todayLogin, long todayAudit) {
        List<WorkbenchServiceVO> list = new ArrayList<>();
        list.add(service("数据库连接", "响应 " + dbLatency + " ms",
                dbLatency <= 200 ? "ok" : dbLatency <= 800 ? "warn" : "err"));

        Runtime runtime = Runtime.getRuntime();
        long used = runtime.totalMemory() - runtime.freeMemory();
        int heap = percent(used, runtime.maxMemory());
        list.add(service("JVM 堆内存", "已用 " + mb(used) + " / " + mb(runtime.maxMemory()),
                heap >= 90 ? "err" : heap >= 85 ? "warn" : "ok"));

        Integer disk = diskUsagePercent();
        list.add(service("磁盘存储", disk == null ? "读取失败" : "已用 " + disk + "%",
                disk == null ? "warn" : disk >= 90 ? "err" : disk >= 80 ? "warn" : "ok"));

        list.add(service("应用运行", "已运行 " + uptime(), "ok"));
        list.add(service("登录审计", "今日成功登录 " + todayLogin + " 次", "ok"));
        list.add(service("操作审计", "今日写入 " + todayAudit + " 条", "ok"));
        return list;
    }

    private List<WorkbenchMetricVO> resources(int dbLatency) {
        List<WorkbenchMetricVO> list = new ArrayList<>();

        Runtime runtime = Runtime.getRuntime();
        long used = runtime.totalMemory() - runtime.freeMemory();
        int heap = percent(used, runtime.maxMemory());
        list.add(metric("JVM 堆内存", heap + "%", heap,
                heap >= 85 ? "warn" : "safe",
                "已用 " + mb(used) + "，上限 " + mb(runtime.maxMemory())));

        Integer disk = diskUsagePercent();
        list.add(metric("磁盘存储", disk == null ? "—" : disk + "%", disk == null ? 0 : disk,
                disk == null ? "warn" : disk >= 90 ? "err" : disk >= 80 ? "warn" : "safe",
                "已用空间占磁盘总量，阈值 80%"));

        list.add(metric("数据库响应", dbLatency + " ms", Math.min(100, percent(dbLatency, DB_BUDGET_MS)),
                dbLatency <= DB_BUDGET_MS ? "safe" : "warn",
                "性能要求 ≤" + DB_BUDGET_MS + " ms，当前占阈值预算 " + Math.min(100, percent(dbLatency, DB_BUDGET_MS)) + "%"));

        int threads = ManagementFactory.getThreadMXBean().getThreadCount();
        list.add(metric("活跃线程", String.valueOf(threads), Math.min(100, threads),
                threads > 300 ? "warn" : "safe", "JVM 当前存活线程数"));
        return list;
    }

    private List<WorkbenchTodoVO> systemTodos(long pending, long expired, long locked, long inactive, int expireDays) {
        List<WorkbenchTodoVO> list = new ArrayList<>();
        if (pending > 0) {
            list.add(todo("待授权账号 " + pending + " 个",
                    "系统管理员只建户不授权，未授予业务角色前账号无法登录；转安全管理员授权",
                    "/system/user", "amber", pending));
        }
        if (expired > 0) {
            list.add(todo("口令超期 " + expired + " 个",
                    "超过策略要求的 " + expireDays + " 天未修改，建议通知本人改密", "/system/user", "red", expired));
        }
        if (locked > 0) {
            list.add(todo("锁定账号 " + locked + " 个",
                    "登录失败触发策略锁定，可在用户管理中人工解锁", "/system/user", "amber", locked));
        }
        if (inactive > 0) {
            list.add(todo("停用 / 冻结账号 " + inactive + " 个",
                    "停用与冻结账号不参与登录与业务，如需恢复请确认后再启用", "/system/user", "gray", inactive));
        }
        return list;
    }

    private List<WorkbenchTodoVO> securityTodos(long pending, long expired, long failedLogin, long denied) {
        List<WorkbenchTodoVO> list = new ArrayList<>();
        if (pending > 0) {
            list.add(todo("待授权账号 " + pending + " 个",
                    "账号已建户但未授予业务角色，授权后即时生效", "/system/user", "amber", pending));
        }
        if (denied > 0) {
            list.add(todo("受保护角色授予被拒 " + denied + " 起",
                    "近 24 小时存在越权授予尝试，服务端已拒绝并记入操作日志", "/system/audit", "red", denied));
        }
        if (failedLogin > 0) {
            list.add(todo("失败登录 " + failedLogin + " 次",
                    "近 24 小时登录失败记录，请核对是否为口令错误或异常尝试", "/system/loginlog", "amber", failedLogin));
        }
        if (expired > 0) {
            list.add(todo("口令超期 " + expired + " 个",
                    "超过安全策略有效期，建议通知本人改密", "/system/policy", "gray", expired));
        }
        return list;
    }

    private List<WorkbenchTodoVO> auditTodos(long fail, long loginFail, long exports, long denied) {
        List<WorkbenchTodoVO> list = new ArrayList<>();
        if (fail > 0) {
            list.add(todo("失败操作 " + fail + " 条",
                    "今日操作日志中结果为失败的记录，需核对失败原因", "/system/audit", "red", fail));
        }
        if (loginFail > 0) {
            list.add(todo("登录失败 " + loginFail + " 次",
                    "今日登录日志失败记录，关注是否存在连续口令错误", "/system/loginlog", "amber", loginFail));
        }
        if (denied > 0) {
            list.add(todo("受保护角色授予被拒 " + denied + " 起",
                    "越权授予尝试被服务端拒绝并留痕", "/system/audit", "amber", denied));
        }
        if (exports > 0) {
            list.add(todo("日志导出 " + exports + " 次",
                    "今日存在导出类操作，导出行为已留痕", "/system/audit", "blue", exports));
        }
        return list;
    }

    private List<WorkbenchKVVO> resultStats(long success, long fail, long total) {
        List<WorkbenchKVVO> list = new ArrayList<>();
        list.add(kv("成功", success, percent(success, total), null));
        list.add(kv("失败", fail, percent(fail, total), null));
        return list;
    }

    private List<WorkbenchBarVO> bars(List<WorkbenchDayCountVO> rows) {
        Map<LocalDate, WorkbenchDayCountVO> indexed = new HashMap<>();
        for (WorkbenchDayCountVO row : safe(rows)) {
            if (row.getDay() != null) {
                indexed.put(row.getDay(), row);
            }
        }
        List<WorkbenchBarVO> list = new ArrayList<>();
        LocalDate today = LocalDate.now();
        for (int i = TREND_DAYS - 1; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            WorkbenchDayCountVO row = indexed.get(day);
            WorkbenchBarVO bar = new WorkbenchBarVO();
            bar.setLabel(String.format(Locale.ROOT, "%02d-%02d", day.getMonthValue(), day.getDayOfMonth()));
            bar.setNum(row == null ? 0 : row.getNum());
            bar.setExtra(row == null ? 0 : row.getExtra());
            list.add(bar);
        }
        return list;
    }

    /**
     * 占比条按最大值归一，避免少量账号时全部占满。
     */
    private List<WorkbenchKVVO> percentify(List<WorkbenchKVVO> rows, java.util.function.UnaryOperator<String> nameMapper) {
        List<WorkbenchKVVO> list = safe(rows);
        long max = list.stream().mapToLong(WorkbenchKVVO::getNum).max().orElse(0);
        for (WorkbenchKVVO row : list) {
            if (nameMapper != null && row.getName() != null) {
                row.setName(nameMapper.apply(row.getName()));
            }
            row.setPercent(percent(row.getNum(), max));
        }
        return rows;
    }

    private List<WorkbenchEventVO> levels(List<WorkbenchEventVO> rows) {
        List<WorkbenchEventVO> list = safe(rows);
        for (WorkbenchEventVO row : list) {
            row.setLevel("FAIL".equals(row.getResult()) ? "err" : "");
            // 展示时间由服务层格式化，避免依赖数据库日期函数（达梦 / 金仓方言差异）
            row.setTimeLabel(row.getCreateTime() == null ? "" : row.getCreateTime().format(EVENT_TIME));
        }
        return list;
    }

    private String scopeLabel(String scope) {
        if (scope == null) {
            return "未设置";
        }
        switch (scope) {
            case "ALL":
                return "全省";
            case "DEPT_AND_CHILD":
                return "本部门及下级";
            case "DEPT":
                return "本部门";
            case "SELF":
                return "仅本人";
            default:
                return scope;
        }
    }

    private int percent(long num, long total) {
        if (total <= 0) {
            return 0;
        }
        return (int) Math.round(num * 100.0 / total);
    }

    private Integer diskUsagePercent() {
        try {
            FileStore store = Files.getFileStore(Paths.get(".").toAbsolutePath());
            long total = store.getTotalSpace();
            if (total <= 0) {
                return null;
            }
            return (int) Math.round((total - store.getUsableSpace()) * 100.0 / total);
        } catch (IOException e) {
            return null;
        }
    }

    private String mb(long bytes) {
        return Math.round(bytes / 1024.0 / 1024.0) + " MB";
    }

    private String uptime() {
        long minutes = ManagementFactory.getRuntimeMXBean().getUptime() / 60000;
        long days = minutes / (60 * 24);
        long hours = minutes % (60 * 24) / 60;
        long rest = minutes % 60;
        if (days > 0) {
            return days + " 天 " + hours + " 小时";
        }
        if (hours > 0) {
            return hours + " 小时 " + rest + " 分";
        }
        return rest + " 分";
    }

    private WorkbenchServiceVO service(String name, String detail, String status) {
        WorkbenchServiceVO vo = new WorkbenchServiceVO();
        vo.setName(name);
        vo.setDetail(detail);
        vo.setStatus(status);
        return vo;
    }

    private WorkbenchMetricVO metric(String name, String value, int percent, String tone, String hint) {
        WorkbenchMetricVO vo = new WorkbenchMetricVO();
        vo.setName(name);
        vo.setValue(value);
        vo.setPercent(percent);
        vo.setTone(tone);
        vo.setHint(hint);
        return vo;
    }

    private WorkbenchKVVO kv(String name, long num, int percent, String note) {
        WorkbenchKVVO vo = new WorkbenchKVVO();
        vo.setName(name);
        vo.setNum(num);
        vo.setPercent(percent);
        vo.setNote(note);
        return vo;
    }

    private WorkbenchTodoVO todo(String title, String hint, String path, String tone, long count) {
        WorkbenchTodoVO vo = new WorkbenchTodoVO();
        vo.setTitle(title);
        vo.setHint(hint);
        vo.setPath(path);
        vo.setTone(tone);
        vo.setCount(count);
        return vo;
    }
}
