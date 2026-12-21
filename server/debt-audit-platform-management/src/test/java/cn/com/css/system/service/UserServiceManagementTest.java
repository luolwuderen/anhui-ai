package cn.com.css.system.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.datascope.DataScopeFilter;
import cn.com.css.system.datascope.service.DataScopeService;
import cn.com.css.system.dto.UpdateUserRequest;
import cn.com.css.system.dto.UserDetailVO;
import cn.com.css.system.dto.UserHealthSummaryVO;
import cn.com.css.system.dto.UserHealthVO;
import cn.com.css.system.dto.UserPermItemVO;
import cn.com.css.system.dto.UserPermissionDiffVO;
import cn.com.css.system.dto.UserPermissionVO;
import cn.com.css.system.dto.UserTimelineVO;
import cn.com.css.system.dto.UserVO;
import cn.com.css.system.entity.SysAuditLog;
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
import cn.com.css.system.service.impl.UserServiceImpl;
import cn.com.css.system.mapper.SysUserRoleMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceManagementTest {

    @Mock
    private SysUserMapper userMapper;
    @Mock
    private SysRoleMapper roleMapper;
    @Mock
    private SysUserRoleMapper userRoleMapper;
    @Mock
    private SysGrantLogMapper grantLogMapper;
    @Mock
    private SysLoginLogMapper loginLogMapper;
    @Mock
    private SysAuditLogMapper auditLogMapper;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private DataScopeService dataScopeService;
    @Mock
    private SecurityPolicyService securityPolicyService;
    @Mock
    private SessionService sessionService;
    @Mock
    private SysDeptMapper deptMapper;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserServiceImpl(userMapper, roleMapper, userRoleMapper, grantLogMapper,
                loginLogMapper, auditLogMapper, passwordEncoder, dataScopeService, securityPolicyService,
                sessionService, deptMapper);
    }

    @Test
    @DisplayName("受保护账号资料不可修改")
    void shouldRejectUpdatingProtectedUser() {
        when(userMapper.selectById(1L)).thenReturn(user(1L, 1, 1, null));
        UpdateUserRequest request = new UpdateUserRequest();
        request.setRealName("新姓名");

        assertThatThrownBy(() -> userService.updateProfile(1L, request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("受保护");
        verify(userMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("待授权且无角色账号可删除")
    void shouldDeletePendingUserWithoutRoles() {
        when(userMapper.selectById(9L)).thenReturn(user(9L, 0, 9, null));
        when(userRoleMapper.countByUserId(9L)).thenReturn(0);

        userService.delete(9L);

        verify(userMapper).deleteById(9L);
    }

    @Test
    @DisplayName("已分配角色的账号不可删除")
    void shouldRejectDeletingUserWithRoles() {
        when(userMapper.selectById(9L)).thenReturn(user(9L, 0, 9, null));
        when(userRoleMapper.countByUserId(9L)).thenReturn(1);

        assertThatThrownBy(() -> userService.delete(9L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("角色授权");
        verify(userMapper, never()).deleteById(anyLong());
    }

    @Test
    @DisplayName("非待授权账号不可删除")
    void shouldRejectDeletingEnabledUser() {
        when(userMapper.selectById(9L)).thenReturn(user(9L, 0, 1, null));

        assertThatThrownBy(() -> userService.delete(9L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("待授权");
    }

    @Test
    @DisplayName("批量操作包含受保护账号时整体拒绝")
    void shouldRejectBatchWithProtectedUser() {
        when(userMapper.selectBatchIds(List.of(1L, 2L)))
                .thenReturn(List.of(user(1L, 1, 1, null), user(2L, 0, 1, null)));

        assertThatThrownBy(() -> userService.batchStatus(List.of(1L, 2L), 0))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("受保护");
        verify(userMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    @DisplayName("批量启用会更新状态并清除登录失败计数")
    void shouldBatchEnableUsers() {
        SysUser first = user(2L, 0, 0, null);
        SysUser second = user(3L, 0, 0, null);
        when(userMapper.selectBatchIds(List.of(2L, 3L))).thenReturn(List.of(first, second));

        userService.batchStatus(List.of(2L, 3L), 1);

        verify(userMapper, org.mockito.Mockito.times(2)).updateById(any(SysUser.class));
        verify(securityPolicyService).registerLoginSuccess(2L);
        verify(securityPolicyService).registerLoginSuccess(3L);
    }

    @Test
    @DisplayName("批量重置口令统一加密并同步安全策略")
    void shouldBatchResetPassword() {
        when(userMapper.selectBatchIds(List.of(2L, 3L)))
                .thenReturn(List.of(user(2L, 0, 1, null), user(3L, 0, 1, null)));
        when(passwordEncoder.encode(any())).thenReturn("ENCODED");

        userService.batchResetPassword(List.of(2L, 3L));

        verify(passwordEncoder).encode(any());
        verify(securityPolicyService).markPasswordChangedByAdmin(eq(2L), eq("ENCODED"));
        verify(securityPolicyService).markPasswordChangedByAdmin(eq(3L), eq("ENCODED"));
    }

    @Test
    @DisplayName("批量操作未选择账号时提示")
    void shouldRejectEmptyBatch() {
        assertThatThrownBy(() -> userService.batchStatus(List.of(), 0))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请先选择账号");
    }

    @Test
    @DisplayName("用户详情返回基本信息与授权登录记录")
    void shouldReturnUserDetail() {
        when(userMapper.selectById(2L)).thenReturn(user(2L, 0, 1, null));
        UserVO vo = new UserVO();
        vo.setId(2L);
        vo.setUsername("liqiang");
        vo.setPhone("13800000002");
        when(userMapper.selectUserVoById(2L)).thenReturn(vo);
        when(dataScopeService.resolveCurrent()).thenReturn(DataScopeFilter.all());
        when(grantLogMapper.selectList(any())).thenReturn(List.of());
        when(loginLogMapper.selectList(any())).thenReturn(List.of());

        UserDetailVO detail = userService.detail(2L);

        assertThat(detail.getUser().getUsername()).isEqualTo("liqiang");
        assertThat(detail.getGrants()).isEmpty();
        assertThat(detail.getLogins()).isEmpty();
    }

    @Test
    @DisplayName("角色授权写入授权台账并记录前后值")
    void shouldRecordGrantLog() {
        when(userMapper.selectById(9L)).thenReturn(user(9L, 0, 9, null));
        SysRole role = new SysRole();
        role.setId(4L);
        role.setName("业务经办");
        role.setStatus(1);
        role.setProtectedFlag(0);
        role.setDataScope("DEPT");
        when(roleMapper.selectById(4L)).thenReturn(role);
        when(userRoleMapper.selectRoleNames(9L)).thenReturn(List.of("旧角色"));

        userService.grantRole(9L, 4L);

        verify(grantLogMapper).insert(org.mockito.ArgumentMatchers.<SysGrantLog>argThat(log ->
                "旧角色".equals(log.getBeforeValue()) && "业务经办".equals(log.getAfterValue())));
    }

    @Test
    @DisplayName("按账号分页查询操作日志")
    void shouldPageAuditLogs() {
        SysUser target = user(2L, 0, 1, null);
        target.setUsername("liqiang");
        when(userMapper.selectById(2L)).thenReturn(target);
        SysAuditLog log = new SysAuditLog();
        log.setId(11L);
        log.setAction("重置口令");
        Page<SysAuditLog> page = new Page<>();
        page.setTotal(1);
        page.setRecords(List.of(log));
        when(auditLogMapper.selectPage(any(), any())).thenReturn(page);

        PageResult<SysAuditLog> result = userService.auditLogsPage(2L, new PageQuery());

        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getRecords().get(0).getAction()).isEqualTo("重置口令");
    }

    @Test
    @DisplayName("账号体检汇总锁定、待授权与长期未登录")
    void shouldSummarizeUserHealth() {
        UserHealthVO locked = healthRow("secadmin", 1, 0,
                LocalDateTime.now().plusHours(2), LocalDateTime.now().minusDays(200));
        UserHealthVO pending = healthRow("newbie", 9, 0, null, null);
        UserHealthVO inactive = healthRow("olduser", 1, 1, null, LocalDateTime.now().minusDays(120));
        when(userMapper.selectUserHealth()).thenReturn(List.of(locked, pending, inactive));

        UserHealthSummaryVO summary = userService.health(90);

        assertThat(summary.getTotal()).isEqualTo(3);
        assertThat(summary.getLocked()).isEqualTo(1);
        assertThat(summary.getPending()).isEqualTo(1);
        assertThat(summary.getInactive()).isEqualTo(2);
        assertThat(summary.getUsers()).extracting(UserHealthVO::getUsername)
                .containsExactlyInAnyOrder("secadmin", "newbie", "olduser");
        assertThat(summary.getUsers().get(0).getReasons()).isNotEmpty();
    }

    @Test
    @DisplayName("生命周期时间线按时间倒序合并事件")
    void shouldBuildTimeline() {
        SysUser target = user(2L, 0, 1, null);
        target.setUsername("liqiang");
        target.setCreateTime(LocalDateTime.now().minusDays(300));
        when(userMapper.selectById(2L)).thenReturn(target);
        SysGrantLog grant = new SysGrantLog();
        grant.setCreateTime(LocalDateTime.now().minusDays(100));
        grant.setBeforeValue("无");
        grant.setAfterValue("业务经办");
        grant.setOperator("secadmin");
        when(grantLogMapper.selectList(any())).thenReturn(List.of(grant));
        SysLoginLog login = new SysLoginLog();
        login.setCreateTime(LocalDateTime.now().minusDays(1));
        login.setSuccess(1);
        login.setIp("10.0.0.8");
        when(loginLogMapper.selectList(any())).thenReturn(List.of(login));
        when(securityPolicyService.snapshot(2L)).thenReturn(null);

        List<UserTimelineVO> events = userService.timeline(2L);

        assertThat(events).extracting(UserTimelineVO::getType)
                .containsExactly("LOGIN", "GRANT", "CREATE");
        assertThat(events.get(1).getDetail()).contains("业务经办").contains("secadmin");
    }

    @Test
    @DisplayName("权限全景按模块归集并取最宽数据范围")
    void shouldBuildPermissionOverview() {
        when(userMapper.selectById(2L)).thenReturn(user(2L, 0, 1, null));
        when(userRoleMapper.selectRoleNames(2L)).thenReturn(List.of("系统管理员"));
        when(userMapper.selectDataScopeByUserId(2L)).thenReturn("ALL");
        UserPermItemVO item = new UserPermItemVO();
        item.setPerm("system:user:list");
        item.setMenuName("用户管理");
        when(userMapper.selectUserPerms(2L)).thenReturn(List.of(item));

        UserPermissionVO overview = userService.permissions(2L);

        assertThat(overview.getRoleNames()).isEqualTo("系统管理员");
        assertThat(overview.getDataScope()).isEqualTo("ALL");
        assertThat(overview.getItems()).singleElement()
                .satisfies(perm -> assertThat(perm.getModule()).isEqualTo("system"));
    }

    @Test
    @DisplayName("手机号格式非法时拒绝保存资料")
    void shouldRejectInvalidPhone() {
        UpdateUserRequest request = new UpdateUserRequest();
        request.setRealName("李强");
        request.setDeptId(3L);
        request.setPhone("12345");

        assertThatThrownBy(() -> userService.updateProfile(2L, request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("手机号格式不正确");
    }

    @Test
    @DisplayName("排序字段仅放行白名单，其余回退默认顺序")
    void shouldWhitelistSortField() {
        assertThat(UserService.resolveSortField("username")).isEqualTo("username");
        assertThat(UserService.resolveSortField("lastLoginTime")).isEqualTo("lastLoginTime");
        assertThat(UserService.resolveSortField("u.id desc --")).isNull();
        assertThat(UserService.resolveSortField(null)).isNull();
        assertThat(UserService.isAsc("lastLoginTime", "desc")).isFalse();
        assertThat(UserService.isAsc("lastLoginTime", "asc")).isTrue();
        assertThat(UserService.isAsc(null, "desc")).isTrue();
    }

    @Test
    @DisplayName("权限差异输出仅左侧、仅右侧与共有权限")
    void shouldDiffPermissions() {
        when(userMapper.selectById(1L)).thenReturn(user(1L, 1, 1, null));
        when(userMapper.selectById(2L)).thenReturn(user(2L, 0, 1, null));
        when(userRoleMapper.selectRoleNames(1L)).thenReturn(List.of("系统管理员"));
        when(userRoleMapper.selectRoleNames(2L)).thenReturn(List.of("业务经办"));
        when(userMapper.selectUserPerms(1L))
                .thenReturn(List.of(perm("system:user:list"), perm("system:user:delete")));
        when(userMapper.selectUserPerms(2L))
                .thenReturn(List.of(perm("system:user:list"), perm("biz:project:list")));

        UserPermissionDiffVO diff = userService.permissionDiff(1L, 2L);

        assertThat(diff.getLeftRoleNames()).isEqualTo("系统管理员");
        assertThat(diff.getRightRoleNames()).isEqualTo("业务经办");
        assertThat(diff.getOnlyLeft()).extracting(UserPermItemVO::getPerm)
                .containsExactly("system:user:delete");
        assertThat(diff.getOnlyRight()).extracting(UserPermItemVO::getPerm)
                .containsExactly("biz:project:list");
        assertThat(diff.getCommon()).extracting(UserPermItemVO::getPerm)
                .containsExactly("system:user:list");
        assertThat(diff.getCommon().get(0).getModule()).isEqualTo("system");
    }

    @Test
    @DisplayName("同一账号或不存在的账号不可比对权限")
    void shouldRejectInvalidPermissionDiff() {
        assertThatThrownBy(() -> userService.permissionDiff(1L, 1L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不同");
        assertThatThrownBy(() -> userService.permissionDiff(1L, null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请选择两个账号");
    }

    private UserPermItemVO perm(String code) {
        UserPermItemVO item = new UserPermItemVO();
        item.setPerm(code);
        item.setMenuName(code);
        return item;
    }

    private UserHealthVO healthRow(String username, Integer status, Integer roleCount,
                                  LocalDateTime lockUntil, LocalDateTime lastLoginTime) {
        UserHealthVO row = new UserHealthVO();
        row.setUsername(username);
        row.setStatus(status);
        row.setRoleCount(roleCount);
        row.setLockUntil(lockUntil);
        row.setLastLoginTime(lastLoginTime);
        return row;
    }

    private SysUser user(Long id, Integer protectedFlag, Integer status, LocalDateTime lastLoginTime) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setProtectedFlag(protectedFlag);
        user.setStatus(status);
        user.setLastLoginTime(lastLoginTime);
        return user;
    }
}
