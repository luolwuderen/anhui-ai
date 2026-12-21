package cn.com.css.system.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.datascope.DataScopeFilter;
import cn.com.css.system.datascope.service.DataScopeService;
import cn.com.css.system.dto.CreateUserRequest;
import cn.com.css.system.dto.UpdateUserRequest;
import cn.com.css.system.dto.UserAuthVO;
import cn.com.css.system.dto.UserAuthorizeRequest;
import cn.com.css.system.dto.UserDetailVO;
import cn.com.css.system.dto.UserHealthSummaryVO;
import cn.com.css.system.dto.UserHealthVO;
import cn.com.css.system.dto.UserPermItemVO;
import cn.com.css.system.dto.UserPermissionDiffVO;
import cn.com.css.system.dto.UserPermissionVO;
import cn.com.css.system.dto.UserSecurityVO;
import cn.com.css.system.dto.UserTimelineVO;
import cn.com.css.system.dto.UserVO;
import cn.com.css.system.entity.SysAuditLog;
import cn.com.css.system.entity.SysDept;
import cn.com.css.system.entity.SysGrantLog;
import cn.com.css.system.entity.SysLoginLog;
import cn.com.css.system.entity.SysRole;
import cn.com.css.system.entity.SysUser;
import cn.com.css.system.mapper.SysAuditLogMapper;
import cn.com.css.system.mapper.SysDeptMapper;
import cn.com.css.system.mapper.SysGrantLogMapper;
import cn.com.css.system.mapper.SysLoginLogMapper;
import cn.com.css.system.mapper.SysRoleMapper;
import cn.com.css.system.mapper.SysUserMapper;
import cn.com.css.system.mapper.SysUserRoleMapper;
import cn.com.css.system.service.SecurityPolicyService;
import cn.com.css.system.service.SessionService;
import cn.com.css.system.service.UserService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static cn.com.css.system.service.UserService.isAsc;
import static cn.com.css.system.service.UserService.isPhoneValid;
import static cn.com.css.system.service.UserService.isUsernameValid;
import static cn.com.css.system.service.UserService.resolveSortField;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private static final int STATUS_DISABLED = 0;
    private static final int STATUS_ENABLED = 1;
    private static final int STATUS_PENDING = 9;

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysGrantLogMapper grantLogMapper;
    private final SysLoginLogMapper loginLogMapper;
    private final SysAuditLogMapper auditLogMapper;
    private final PasswordEncoder passwordEncoder;
    private final DataScopeService dataScopeService;
    private final SecurityPolicyService securityPolicyService;
    private final SessionService sessionService;
    private final SysDeptMapper deptMapper;

    @Override
    public PageResult<UserVO> page(PageQuery query, String keyword, Long deptId, Integer status, Long roleId,
                                   String sortField, String sortOrder) {
        Page<UserVO> page = new Page<>(query.safePageNum(), query.safePageSize());
        String field = resolveSortField(sortField);
        boolean asc = isAsc(sortField, sortOrder);
        IPage<UserVO> result;
        if (deptId == null) {
            result = userMapper.selectUserPage(page, keyword, deptId, status, roleId, field, asc);
        } else {
            // 组织机构按机关查看账号：取该节点及全部下级的账号
            result = userMapper.selectUserPageByDeptIds(page, keyword, status, roleId,
                    userMapper.selectDeptSubtreeIds(deptId), field, asc);
        }
        if (!dataScopeService.resolveCurrent().unrestricted()) {
            result.getRecords().forEach(user -> user.setPhone(maskPhone(user.getPhone())));
        }
        return PageResult.of(result.getTotal(), result.getRecords());
    }



    private String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) {
            return phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    @Transactional
    @Override
    public void create(CreateUserRequest request) {
        validateUsername(request.getUsername());
        validatePhone(request.getPhone());
        assertDeptEnabled(request.getDeptId(), null);
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, request.getUsername()));
        if (exists != null && exists > 0) {
            throw new BizException("账号已存在");
        }
        SysUser user = new SysUser();
        user.setUsername(request.getUsername());
        user.setRealName(request.getRealName());
        user.setDeptId(request.getDeptId());
        user.setPhone(request.getPhone());
        user.setPassword(passwordEncoder.encode(DEFAULT_PASSWORD));
        user.setStatus(STATUS_PENDING);
        user.setProtectedFlag(0);
        user.setCreateTime(LocalDateTime.now());
        user.setUpdateTime(LocalDateTime.now());
        userMapper.insert(user);
        securityPolicyService.markPasswordChangedByAdmin(user.getId(), user.getPassword());
    }

    @Override
    public void changeStatus(Long id, Integer status) {
        SysUser user = requireUser(id);
        if (Integer.valueOf(1).equals(user.getProtectedFlag())) {
            throw new BizException("受保护账号不允许停用或冻结");
        }
        SysUser update = new SysUser();
        update.setId(id);
        update.setStatus(status);
        update.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(update);
        if (Integer.valueOf(1).equals(status)) {
            securityPolicyService.registerLoginSuccess(id);
        }
    }

    @Override
    public void resetPassword(Long id) {
        SysUser user = requireUser(id);
        if (Integer.valueOf(1).equals(user.getProtectedFlag())) {
            throw new BizException("受保护账号不允许重置口令");
        }
        String encoded = passwordEncoder.encode(DEFAULT_PASSWORD);
        SysUser update = new SysUser();
        update.setId(id);
        update.setPassword(encoded);
        update.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(update);
        securityPolicyService.markPasswordChangedByAdmin(id, encoded);
    }

    @Transactional
    @Override
    public void grantRole(Long id, Long roleId) {
        requireUser(id);
        SysRole role = roleMapper.selectById(roleId);
        if (role == null || role.getStatus() == null || role.getStatus() != 1) {
            throw new BizException("角色不存在或已停用");
        }
        if (Integer.valueOf(1).equals(role.getProtectedFlag())) {
            throw new BizException("三员角色为受保护角色，不可授予");
        }
        List<String> beforeNames = userRoleMapper.selectRoleNames(id);
        userRoleMapper.deleteByUserId(id);
        userRoleMapper.insertOne(id, roleId);
        SysUser update = new SysUser();
        update.setId(id);
        update.setStatus(STATUS_ENABLED);
        update.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(update);

        SysGrantLog grantLog = new SysGrantLog();
        grantLog.setUserId(id);
        grantLog.setRoleId(roleId);
        grantLog.setDataScope(role.getDataScope());
        grantLog.setExpireType("PERMANENT");
        grantLog.setReason("角色授权");
        grantLog.setOperator(currentOperator());
        grantLog.setBeforeValue(beforeNames.isEmpty() ? "无" : String.join("、", beforeNames));
        grantLog.setAfterValue(role.getName());
        grantLog.setCreateTime(LocalDateTime.now());
        grantLogMapper.insert(grantLog);
    }

    @Override
    public PageResult<UserAuthVO> authorizations(PageQuery query, String keyword, Integer status,
                                                 Long roleId, boolean onlyGranted) {
        IPage<UserAuthVO> page = userMapper.selectAuthorizationPage(
                new Page<>(query.safePageNum(), query.safePageSize()), keyword, status, roleId, onlyGranted);
        return PageResult.of(page.getTotal(), page.getRecords());
    }

    @Transactional
    @Override
    public void authorize(Long id, UserAuthorizeRequest request) {
        SysUser user = requireUser(id);
        if (Integer.valueOf(1).equals(user.getProtectedFlag())) {
            throw new BizException("三员账号由系统初始化维护，不可在此调整授权");
        }
        SysRole role = roleMapper.selectById(request.getRoleId());
        if (role == null || !Integer.valueOf(1).equals(role.getStatus())) {
            throw new BizException("角色不存在或已停用");
        }
        if (Integer.valueOf(1).equals(role.getProtectedFlag())) {
            throw new BizException("三员角色为受保护角色，不可授予");
        }
        String reason = request.getReason() == null ? "" : request.getReason().trim();
        if (reason.isEmpty()) {
            throw new BizException("请填写授权事由（审计留痕要求）");
        }
        List<String> beforeNames = userRoleMapper.selectRoleNames(id);
        userRoleMapper.deleteByUserId(id);
        userRoleMapper.insertOne(id, role.getId());
        SysUser update = new SysUser();
        update.setId(id);
        update.setStatus(STATUS_ENABLED);
        update.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(update);

        SysGrantLog grantLog = new SysGrantLog();
        grantLog.setUserId(id);
        grantLog.setRoleId(role.getId());
        grantLog.setDataScope(role.getDataScope());
        grantLog.setExpireType(normalizeExpireType(request.getExpireType()));
        grantLog.setReason(reason);
        grantLog.setOperator(currentOperator());
        grantLog.setBeforeValue(beforeNames.isEmpty() ? "未授权" : String.join("、", beforeNames));
        grantLog.setAfterValue(role.getName());
        grantLog.setCreateTime(LocalDateTime.now());
        grantLogMapper.insert(grantLog);
    }

    @Transactional
    @Override
    public void revokeGrant(Long id) {
        SysUser user = requireUser(id);
        if (Integer.valueOf(1).equals(user.getProtectedFlag())) {
            throw new BizException("三员账号由系统初始化维护，不可回收授权");
        }
        List<String> beforeNames = userRoleMapper.selectRoleNames(id);
        if (beforeNames.isEmpty()) {
            throw new BizException("该账号当前未授权角色");
        }
        userRoleMapper.deleteByUserId(id);
        SysUser update = new SysUser();
        update.setId(id);
        update.setStatus(STATUS_PENDING);
        update.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(update);
        sessionService.revokeAllByUser(id);

        SysGrantLog grantLog = new SysGrantLog();
        grantLog.setUserId(id);
        grantLog.setDataScope(null);
        grantLog.setExpireType("PERMANENT");
        grantLog.setReason("回收角色授权");
        grantLog.setOperator(currentOperator());
        grantLog.setBeforeValue(String.join("、", beforeNames));
        grantLog.setAfterValue("未授权");
        grantLog.setCreateTime(LocalDateTime.now());
        grantLogMapper.insert(grantLog);
    }

    private String normalizeExpireType(String expireType) {
        if ("ONE_YEAR".equals(expireType) || "HALF_YEAR".equals(expireType) || "QUARTER".equals(expireType)) {
            return expireType;
        }
        return "PERMANENT";
    }

    @Override
    public UserDetailVO detail(Long id) {
        requireUser(id);
        UserVO user = userMapper.selectUserVoById(id);
        if (user == null) {
            throw new BizException("用户不存在");
        }
        if (!dataScopeService.resolveCurrent().unrestricted()) {
            user.setPhone(maskPhone(user.getPhone()));
        }
        UserDetailVO detail = new UserDetailVO();
        detail.setUser(user);
        detail.setSecurity(securityPolicyService.snapshot(id));
        detail.setGrants(grantLogMapper.selectList(new LambdaQueryWrapper<SysGrantLog>()
                .eq(SysGrantLog::getUserId, id)
                .orderByDesc(SysGrantLog::getId)
                .last("limit 10")));
        detail.setLogins(loginLogMapper.selectList(new LambdaQueryWrapper<SysLoginLog>()
                .eq(SysLoginLog::getUsername, user.getUsername())
                .orderByDesc(SysLoginLog::getId)
                .last("limit 5")));
        return detail;
    }

    @Override
    public PageResult<SysGrantLog> grantsPage(Long id, PageQuery query) {
        requireUser(id);
        IPage<SysGrantLog> page = grantLogMapper.selectPage(
                new Page<>(query.safePageNum(), query.safePageSize()),
                new LambdaQueryWrapper<SysGrantLog>()
                        .eq(SysGrantLog::getUserId, id)
                        .orderByDesc(SysGrantLog::getId));
        return PageResult.of(page.getTotal(), page.getRecords());
    }

    @Override
    public PageResult<SysLoginLog> loginsPage(Long id, PageQuery query) {
        SysUser user = requireUser(id);
        IPage<SysLoginLog> page = loginLogMapper.selectPage(
                new Page<>(query.safePageNum(), query.safePageSize()),
                new LambdaQueryWrapper<SysLoginLog>()
                        .eq(SysLoginLog::getUsername, user.getUsername())
                        .orderByDesc(SysLoginLog::getId));
        return PageResult.of(page.getTotal(), page.getRecords());
    }

    @Override
    public PageResult<SysAuditLog> auditLogsPage(Long id, PageQuery query) {
        SysUser user = requireUser(id);
        IPage<SysAuditLog> page = auditLogMapper.selectPage(
                new Page<>(query.safePageNum(), query.safePageSize()),
                new LambdaQueryWrapper<SysAuditLog>()
                        .eq(SysAuditLog::getUsername, user.getUsername())
                        .orderByDesc(SysAuditLog::getId));
        return PageResult.of(page.getTotal(), page.getRecords());
    }

    @Override
    public UserHealthSummaryVO health(int inactiveDays) {
        int days = Math.min(365, Math.max(1, inactiveDays));
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime threshold = now.minusDays(days);
        UserHealthSummaryVO summary = new UserHealthSummaryVO();
        summary.setInactiveDays(days);
        List<UserHealthVO> rows = userMapper.selectUserHealth();
        if (rows == null) {
            return summary;
        }
        summary.setTotal(rows.size());
        for (UserHealthVO row : rows) {
            List<String> reasons = new ArrayList<>();
            boolean pending = Integer.valueOf(STATUS_PENDING).equals(row.getStatus());
            if (row.getLockUntil() != null && row.getLockUntil().isAfter(now)) {
                reasons.add("锁定中");
                summary.setLocked(summary.getLocked() + 1);
            }
            if (pending) {
                reasons.add("待授权");
                summary.setPending(summary.getPending() + 1);
            }
            int roleCount = row.getRoleCount() == null ? 0 : row.getRoleCount();
            if (!pending && roleCount == 0) {
                reasons.add("未分配角色");
                summary.setNoRole(summary.getNoRole() + 1);
            }
            if (!pending && (row.getLastLoginTime() == null
                    || row.getLastLoginTime().isBefore(threshold))) {
                reasons.add(row.getLastLoginTime() == null ? "从未登录" : "超 " + days + " 天未登录");
                summary.setInactive(summary.getInactive() + 1);
            }
            row.setReasons(reasons);
            if (!reasons.isEmpty()) {
                summary.getUsers().add(row);
            }
        }
        return summary;
    }

    @Override
    public List<UserTimelineVO> timeline(Long id) {
        SysUser user = requireUser(id);
        List<UserTimelineVO> events = new ArrayList<>();
        addEvent(events, user.getCreateTime(), "CREATE", "账号创建",
                "账号 " + user.getUsername() + " 创建", "gray");
        List<SysGrantLog> grants = grantLogMapper.selectList(new LambdaQueryWrapper<SysGrantLog>()
                .eq(SysGrantLog::getUserId, id)
                .orderByDesc(SysGrantLog::getId)
                .last("limit 10"));
        if (grants != null) {
            grants.forEach(log -> addEvent(events, log.getCreateTime(), "GRANT", "角色授权",
                    "由「" + safe(log.getBeforeValue()) + "」变更为「" + safe(log.getAfterValue())
                            + "」，操作人 " + safe(log.getOperator()), "blue"));
        }
        List<SysLoginLog> logins = loginLogMapper.selectList(new LambdaQueryWrapper<SysLoginLog>()
                .eq(SysLoginLog::getUsername, user.getUsername())
                .orderByDesc(SysLoginLog::getId)
                .last("limit 10"));
        if (logins != null) {
            logins.forEach(log -> {
                boolean success = Integer.valueOf(1).equals(log.getSuccess());
                addEvent(events, log.getCreateTime(), "LOGIN", success ? "登录成功" : "登录失败",
                        (log.getIp() == null ? "" : "IP " + log.getIp())
                                + (log.getFailReason() == null ? "" : "，" + log.getFailReason()),
                        success ? "green" : "red");
            });
        }
        UserSecurityVO security = securityPolicyService.snapshot(id);
        if (security != null && security.getPasswordUpdateTime() != null) {
            addEvent(events, security.getPasswordUpdateTime(), "PASSWORD", "口令更新",
                    "口令已更新", "amber");
        }
        if (security != null && security.getLockUntil() != null
                && security.getLockUntil().isAfter(LocalDateTime.now())) {
            addEvent(events, security.getLockUntil(), "LOCK", "账号锁定中",
                    "锁定至 " + security.getLockUntil(), "red");
        }
        events.sort(Comparator.comparing(UserTimelineVO::getTime).reversed());
        return events.size() > 30 ? new ArrayList<>(events.subList(0, 30)) : events;
    }

    @Override
    public UserPermissionVO permissions(Long id) {
        requireUser(id);
        UserPermissionVO vo = new UserPermissionVO();
        List<String> roleNames = userRoleMapper.selectRoleNames(id);
        vo.setRoleNames(roleNames == null || roleNames.isEmpty() ? "" : String.join("、", roleNames));
        vo.setDataScope(userMapper.selectDataScopeByUserId(id));
        vo.setItems(withModule(userMapper.selectUserPerms(id)));
        return vo;
    }

    @Override
    public UserPermissionDiffVO permissionDiff(Long leftId, Long rightId) {
        if (leftId == null || rightId == null) {
            throw new BizException("请选择两个账号进行对比");
        }
        if (leftId.equals(rightId)) {
            throw new BizException("请选择两个不同的账号");
        }
        SysUser left = requireUser(leftId);
        SysUser right = requireUser(rightId);
        List<UserPermItemVO> leftItems = withModule(userMapper.selectUserPerms(leftId));
        List<UserPermItemVO> rightItems = withModule(userMapper.selectUserPerms(rightId));

        Map<String, UserPermItemVO> leftMap = new LinkedHashMap<>();
        leftItems.forEach(item -> leftMap.put(item.getPerm(), item));
        Map<String, UserPermItemVO> rightMap = new LinkedHashMap<>();
        rightItems.forEach(item -> rightMap.put(item.getPerm(), item));

        UserPermissionDiffVO vo = new UserPermissionDiffVO();
        vo.setLeftUsername(left.getUsername());
        vo.setRightUsername(right.getUsername());
        vo.setLeftRoleNames(roleNames(leftId));
        vo.setRightRoleNames(roleNames(rightId));
        vo.setLeftCount(leftMap.size());
        vo.setRightCount(rightMap.size());
        leftMap.forEach((perm, item) -> {
            if (rightMap.containsKey(perm)) {
                vo.getCommon().add(item);
            } else {
                vo.getOnlyLeft().add(item);
            }
        });
        rightMap.forEach((perm, item) -> {
            if (!leftMap.containsKey(perm)) {
                vo.getOnlyRight().add(item);
            }
        });
        return vo;
    }

    private String roleNames(Long userId) {
        List<String> names = userRoleMapper.selectRoleNames(userId);
        return names == null || names.isEmpty() ? "" : String.join("、", names);
    }

    private List<UserPermItemVO> withModule(List<UserPermItemVO> items) {
        List<UserPermItemVO> result = items == null ? new ArrayList<>() : new ArrayList<>(items);
        for (UserPermItemVO item : result) {
            String perm = item.getPerm() == null ? "" : item.getPerm();
            int index = perm.indexOf(':');
            item.setModule(index > 0 ? perm.substring(0, index) : "其他");
        }
        return result;
    }

    private void addEvent(List<UserTimelineVO> events, LocalDateTime time, String type,
                          String title, String detail, String color) {
        if (time == null) {
            return;
        }
        UserTimelineVO event = new UserTimelineVO();
        event.setTime(time);
        event.setType(type);
        event.setTitle(title);
        event.setDetail(detail);
        event.setColor(color);
        events.add(event);
    }

    private String safe(String value) {
        return value == null || value.isBlank() ? "无" : value;
    }

    private void validateUsername(String username) {
        if (username != null && !isUsernameValid(username)) {
            throw new BizException("账号需以字母开头，3-20 位字母、数字或下划线");
        }
    }

    private void validatePhone(String phone) {
        if (phone != null && !phone.isBlank() && !isPhoneValid(phone)) {
            throw new BizException("手机号格式不正确，应为 11 位大陆手机号");
        }
    }



    @Override
    public void forcePasswordChange(Long id) {
        SysUser user = requireUser(id);
        if (Integer.valueOf(1).equals(user.getProtectedFlag())) {
            throw new BizException("受保护账号不允许强制改密");
        }
        securityPolicyService.requirePasswordChange(id);
    }

    private String currentOperator() {
        try {
            LoginUser user = CurrentUserHolder.get();
            return user == null ? "system" : user.getUsername();
        } catch (Exception ignored) {
            return "system";
        }
    }

    @Transactional
    @Override
    public void updateProfile(Long id, UpdateUserRequest request) {
        validatePhone(request.getPhone());
        SysUser user = requireUser(id);
        if (Integer.valueOf(1).equals(user.getProtectedFlag())) {
            throw new BizException("受保护账号资料不允许修改");
        }
        assertDeptEnabled(request.getDeptId(), user.getDeptId());
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, id)
                .set(SysUser::getRealName, request.getRealName())
                .set(SysUser::getDeptId, request.getDeptId())
                .set(SysUser::getPhone, request.getPhone())
                .set(SysUser::getUpdateTime, LocalDateTime.now()));
    }

    /**
     * 停用部门不可建户、不可调入；账号保留在原部门时允许继续维护。
     */
    private void assertDeptEnabled(Long deptId, Long currentDeptId) {
        if (deptId == null) {
            throw new BizException("请选择所属部门");
        }
        if (deptId.equals(currentDeptId)) {
            return;
        }
        SysDept dept = deptMapper.selectById(deptId);
        if (dept == null) {
            throw new BizException("所属部门不存在");
        }
        if (!Integer.valueOf(1).equals(dept.getStatus())) {
            throw new BizException("所属部门已停用，请选择启用状态的部门");
        }
    }

    @Transactional
    @Override
    public void delete(Long id) {
        SysUser user = requireUser(id);
        if (Integer.valueOf(1).equals(user.getProtectedFlag())) {
            throw new BizException("受保护账号不允许删除");
        }
        if (!Integer.valueOf(STATUS_PENDING).equals(user.getStatus())) {
            throw new BizException("仅允许删除待授权状态的账号");
        }
        if (user.getLastLoginTime() != null) {
            throw new BizException("该账号已有登录记录，不允许删除");
        }
        if (userRoleMapper.countByUserId(id) > 0) {
            throw new BizException("请先移除该账号的角色授权");
        }
        userMapper.deleteById(id);
    }

    @Transactional
    @Override
    public void batchStatus(List<Long> ids, Integer status) {
        if (status == null || (status != STATUS_DISABLED && status != STATUS_ENABLED)) {
            throw new BizException("仅支持批量启用或停用");
        }
        List<SysUser> users = requireUsers(ids);
        assertNoProtected(users);
        for (SysUser user : users) {
            SysUser update = new SysUser();
            update.setId(user.getId());
            update.setStatus(status);
            update.setUpdateTime(LocalDateTime.now());
            userMapper.updateById(update);
            if (status == STATUS_ENABLED) {
                securityPolicyService.registerLoginSuccess(user.getId());
            }
        }
    }

    @Transactional
    @Override
    public void batchResetPassword(List<Long> ids) {
        List<SysUser> users = requireUsers(ids);
        assertNoProtected(users);
        String encoded = passwordEncoder.encode(DEFAULT_PASSWORD);
        for (SysUser user : users) {
            SysUser update = new SysUser();
            update.setId(user.getId());
            update.setPassword(encoded);
            update.setUpdateTime(LocalDateTime.now());
            userMapper.updateById(update);
            securityPolicyService.markPasswordChangedByAdmin(user.getId(), encoded);
        }
    }

    private SysUser requireUser(Long id) {
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw new BizException("用户不存在");
        }
        return user;
    }

    private List<SysUser> requireUsers(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BizException("请先选择账号");
        }
        List<SysUser> users = userMapper.selectBatchIds(ids);
        if (users.size() != new HashSet<>(ids).size()) {
            throw new BizException("部分账号不存在，请刷新后重试");
        }
        return users;
    }

    private void assertNoProtected(List<SysUser> users) {
        boolean hasProtected = users.stream()
                .anyMatch(user -> Integer.valueOf(1).equals(user.getProtectedFlag()));
        if (hasProtected) {
            throw new BizException("所选账号包含受保护账号，请取消勾选后重试");
        }
    }
}
