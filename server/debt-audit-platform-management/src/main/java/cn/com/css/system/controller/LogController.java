package cn.com.css.system.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.api.Result;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.entity.SysAuditLog;
import cn.com.css.system.entity.SysLoginLog;
import cn.com.css.system.dto.UserRoleNameVO;
import cn.com.css.system.mapper.SysAuditLogMapper;
import cn.com.css.system.mapper.SysLoginLogMapper;
import cn.com.css.system.mapper.SysRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/system/logs")
@RequiredArgsConstructor
public class LogController {

    private final SysAuditLogMapper auditLogMapper;
    private final SysLoginLogMapper loginLogMapper;
    private final SysRoleMapper roleMapper;

    @GetMapping("/audit")
    @PreAuthorize("hasAuthority('system:audit:list')")
    public Result<PageResult<SysAuditLog>> audit(PageQuery query,
                                                 @RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) String module,
                                                 @RequestParam(required = false) String username,
                                                 @RequestParam(required = false) String result,
                                                 @RequestParam(required = false) String startDate,
                                                 @RequestParam(required = false) String endDate,
                                                 @RequestParam(required = false) Integer hour) {
        IPage<SysAuditLog> page = auditLogMapper.selectPage(
                new Page<>(query.safePageNum(), query.safePageSize()),
                auditFilter(keyword, module, username, result, startDate, endDate, hour));
        fillRoles(page.getRecords());
        return Result.ok(PageResult.of(page.getTotal(), page.getRecords()));
    }

    /** 操作日志导出：沿用列表筛选条件，最多导出 1 万条，CSV 带 BOM 便于 Excel 直接打开 */
    @GetMapping("/audit/export")
    @PreAuthorize("hasAuthority('system:audit:list')")
    public ResponseEntity<byte[]> exportAudit(@RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) String module,
                                              @RequestParam(required = false) String username,
                                              @RequestParam(required = false) String result,
                                              @RequestParam(required = false) String startDate,
                                              @RequestParam(required = false) String endDate,
                                              @RequestParam(required = false) Integer hour) {
        List<SysAuditLog> rows = auditLogMapper.selectList(
                auditFilter(keyword, module, username, result, startDate, endDate, hour)
                        .last("limit 10000"));
        fillRoles(rows);
        StringBuilder csv = new StringBuilder("\uFEFF日志ID,操作时间,操作人,角色,模块,动作,操作对象,结果,来源IP\n");
        for (SysAuditLog row : rows) {
            csv.append(csvCell(row.getId())).append(',')
                    .append(csvCell(row.getCreateTime())).append(',')
                    .append(csvCell(row.getUsername())).append(',')
                    .append(csvCell(row.getRoleName())).append(',')
                    .append(csvCell(row.getModule())).append(',')
                    .append(csvCell(row.getAction())).append(',')
                    .append(csvCell(row.getTarget())).append(',')
                    .append(csvCell(row.getResult())).append(',')
                    .append(csvCell(row.getIp())).append('\n');
        }
        String fileName = URLEncoder.encode("操作日志-" + LocalDate.now() + ".csv", StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename*=UTF-8''" + fileName)
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    private LambdaQueryWrapper<SysAuditLog> auditFilter(String keyword, String module, String username,
                                                        String result, String startDate, String endDate,
                                                        Integer hour) {
        if (hour != null && (hour < 0 || hour > 23)) {
            throw new BizException("时段应为 0—23 时");
        }
        LambdaQueryWrapper<SysAuditLog> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(SysAuditLog::getUsername, keyword)
                    .or().like(SysAuditLog::getModule, keyword)
                    .or().like(SysAuditLog::getAction, keyword)
                    .or().like(SysAuditLog::getTarget, keyword));
        }
        wrapper.like(StringUtils.hasText(module), SysAuditLog::getModule, module)
                .like(StringUtils.hasText(username), SysAuditLog::getUsername, username)
                .eq(StringUtils.hasText(result), SysAuditLog::getResult, result)
                .ge(StringUtils.hasText(startDate), SysAuditLog::getCreateTime, startOf(startDate))
                .le(StringUtils.hasText(endDate), SysAuditLog::getCreateTime, endOf(endDate))
                .apply(hour != null, "extract(hour from create_time) = {0}", hour)
                .orderByDesc(SysAuditLog::getId);
        return wrapper;
    }

    /** 按操作人补齐角色名称：一次批量查询，避免逐行回查。 */
    private void fillRoles(List<SysAuditLog> rows) {
        List<Long> userIds = rows.stream()
                .map(SysAuditLog::getUserId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (userIds.isEmpty()) {
            return;
        }
        Map<Long, String> roleMap = roleMapper.selectRoleNamesByUserIds(userIds).stream()
                .collect(Collectors.groupingBy(UserRoleNameVO::getUserId,
                        Collectors.mapping(UserRoleNameVO::getRoleName, Collectors.joining("、"))));
        rows.forEach(row -> row.setRoleName(row.getUserId() == null ? null : roleMap.get(row.getUserId())));
    }

    private String csvCell(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value).replace("\"", "\"\"");
        return '"' + text + '"';
    }

    @GetMapping("/login")
    @PreAuthorize("hasAuthority('system:loginlog:list')")
    public Result<PageResult<SysLoginLog>> login(PageQuery query,
                                                 @RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) String loginType,
                                                 @RequestParam(required = false) Integer success,
                                                 @RequestParam(required = false) String startDate,
                                                 @RequestParam(required = false) String endDate) {
        LambdaQueryWrapper<SysLoginLog> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(SysLoginLog::getUsername, keyword)
                    .or().like(SysLoginLog::getRealName, keyword)
                    .or().like(SysLoginLog::getDeptName, keyword));
        }
        wrapper.eq(StringUtils.hasText(loginType), SysLoginLog::getLoginType, loginType)
                .eq(success != null, SysLoginLog::getSuccess, success)
                .ge(StringUtils.hasText(startDate), SysLoginLog::getCreateTime, startOf(startDate))
                .le(StringUtils.hasText(endDate), SysLoginLog::getCreateTime, endOf(endDate))
                .orderByDesc(SysLoginLog::getId);
        IPage<SysLoginLog> page = loginLogMapper.selectPage(
                new Page<>(query.safePageNum(), query.safePageSize()), wrapper);
        return Result.ok(PageResult.of(page.getTotal(), page.getRecords()));
    }

    private LocalDateTime startOf(String date) {
        return StringUtils.hasText(date) ? parseDate(date).atStartOfDay() : null;
    }

    private LocalDateTime endOf(String date) {
        return StringUtils.hasText(date) ? parseDate(date).atTime(LocalTime.MAX) : null;
    }

    private LocalDate parseDate(String date) {
        try {
            return LocalDate.parse(date.trim());
        } catch (DateTimeParseException e) {
            throw new BizException("日期格式应为 yyyy-MM-dd");
        }
    }
}
