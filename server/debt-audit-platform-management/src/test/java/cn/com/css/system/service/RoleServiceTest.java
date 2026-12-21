package cn.com.css.system.service;

import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.dto.RoleRequest;
import cn.com.css.system.entity.SysRole;
import cn.com.css.system.entity.SysUser;
import cn.com.css.system.mapper.SysGrantLogMapper;
import cn.com.css.system.mapper.SysRoleMapper;
import cn.com.css.system.mapper.SysRoleMenuMapper;
import cn.com.css.system.mapper.SysUserMapper;
import cn.com.css.system.mapper.SysUserRoleMapper;
import cn.com.css.system.service.impl.RoleServiceImpl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class RoleServiceTest {

    @Mock
    private SysRoleMapper roleMapper;

    @Mock
    private SysUserMapper userMapper;

    @Mock
    private SysUserRoleMapper userRoleMapper;

    @Mock
    private SysRoleMenuMapper roleMenuMapper;

    @Mock
    private SysGrantLogMapper grantLogMapper;

    @Mock
    private UserService userService;

    private RoleService roleService;

    @BeforeEach
    void setUp() {
        roleService = new RoleServiceImpl(roleMapper, userMapper, userRoleMapper, roleMenuMapper,
                grantLogMapper, userService);
    }

    @Test
    @DisplayName("三员角色不可删除")
    void shouldRejectDeletingProtectedRole() {
        when(roleMapper.selectById(2L)).thenReturn(role(2L, "SEC_ADMIN", 1, 1));

        assertThatThrownBy(() -> roleService.delete(2L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("三员角色不可删除");
        verify(roleMapper, never()).deleteById(anyLong());
    }

    @Test
    @DisplayName("已分配用户的角色不可删除")
    void shouldRejectDeletingRoleInUse() {
        when(roleMapper.selectById(5L)).thenReturn(role(5L, "BIZ_USER", 1, 0));
        when(userRoleMapper.countByRoleId(5L)).thenReturn(3);

        assertThatThrownBy(() -> roleService.delete(5L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已分配给用户");
        verify(roleMenuMapper, never()).deleteByRoleId(anyLong());
    }

    @Test
    @DisplayName("删除普通角色时同步清理角色菜单授权")
    void shouldCleanRoleMenusWhenDeletingRole() {
        when(roleMapper.selectById(6L)).thenReturn(role(6L, "TEMP", 1, 0));
        when(userRoleMapper.countByRoleId(6L)).thenReturn(0);

        roleService.delete(6L);

        verify(roleMenuMapper).deleteByRoleId(6L);
        verify(roleMapper).deleteById(6L);
    }

    @Test
    @DisplayName("保存角色菜单时去重并重建授权")
    void shouldReplaceRoleMenusWithDistinctIds() {
        when(roleMapper.selectById(6L)).thenReturn(role(6L, "TEMP", 1, 0));

        roleService.saveMenus(6L, Arrays.asList(1L, 1L, 10L, null));

        verify(roleMenuMapper).deleteByRoleId(6L);
        verify(roleMenuMapper).insertOne(6L, 1L);
        verify(roleMenuMapper, times(1)).insertOne(6L, 1L);
        verify(roleMenuMapper).insertOne(6L, 10L);
        verify(roleMenuMapper, times(2)).insertOne(anyLong(), anyLong());
    }

    @Test
    @DisplayName("三员角色菜单权限不可调整")
    void shouldRejectSavingMenusForProtectedRole() {
        when(roleMapper.selectById(2L)).thenReturn(role(2L, "SEC_ADMIN", 1, 1));

        assertThatThrownBy(() -> roleService.saveMenus(2L, List.of(1L)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不可调整");
        verify(roleMenuMapper, never()).deleteByRoleId(anyLong());
    }

    @Test
    @DisplayName("角色编码重复时不允许新建")
    void shouldRejectDuplicateRoleCode() {
        RoleRequest request = new RoleRequest();
        request.setCode("SEC_ADMIN");
        request.setName("安全管理员");
        when(roleMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> roleService.create(request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("角色编码已存在");
        verify(roleMapper, never()).insert(any(SysRole.class));
    }

    @Test
    @DisplayName("新建角色默认启用且非三员角色")
    void shouldCreateEnabledRole() {
        RoleRequest request = new RoleRequest();
        request.setCode("AUDITOR");
        request.setName("复核员");
        when(roleMapper.selectCount(any())).thenReturn(0L);

        roleService.create(request);

        verify(roleMapper).insert(org.mockito.ArgumentMatchers.<SysRole>argThat(role ->
                "AUDITOR".equals(role.getCode())
                        && Integer.valueOf(1).equals(role.getStatus())
                        && Integer.valueOf(0).equals(role.getProtectedFlag())
                        && "DEPT".equals(role.getDataScope())));
    }

    @Test
    @DisplayName("角色分页返回总数与记录")
    void shouldPageRoles() {
        Page<SysRole> page = new Page<>(1, 10);
        page.setTotal(1);
        page.setRecords(List.of(role(1L, "SYS_ADMIN", 1, 1)));
        when(roleMapper.selectPage(any(), any())).thenReturn(page);

        PageResult<SysRole> result = roleService.page(new PageQuery(), "管理员", 1);

        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getRecords()).hasSize(1);
    }

    @Test
    @DisplayName("三员角色成员不可移除")
    void shouldRejectRemovingMemberFromProtectedRole() {
        when(roleMapper.selectById(2L)).thenReturn(role(2L, "SEC_ADMIN", 1, 1));

        assertThatThrownBy(() -> roleService.removeMember(2L, 9L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不可调整");
        verify(userRoleMapper, never()).deleteByRoleAndUser(anyLong(), anyLong());
    }

    @Test
    @DisplayName("非本角色用户不可移除")
    void shouldRejectRemovingNonMember() {
        when(roleMapper.selectById(5L)).thenReturn(role(5L, "BIZ_USER", 1, 0));
        when(userRoleMapper.countByRoleAndUser(5L, 9L)).thenReturn(0);

        assertThatThrownBy(() -> roleService.removeMember(5L, 9L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不属于此角色");
        verify(userRoleMapper, never()).deleteByRoleAndUser(anyLong(), anyLong());
    }

    @Test
    @DisplayName("移除最后一个角色后用户回到待授权状态")
    void shouldMarkUserPendingAfterRemovingLastRole() {
        when(roleMapper.selectById(5L)).thenReturn(role(5L, "BIZ_USER", 1, 0));
        when(userRoleMapper.countByRoleAndUser(5L, 9L)).thenReturn(1);
        when(userRoleMapper.countByUserId(9L)).thenReturn(0);

        roleService.removeMember(5L, 9L);

        verify(userRoleMapper).deleteByRoleAndUser(5L, 9L);
        verify(userMapper).updateById(org.mockito.ArgumentMatchers.<SysUser>argThat(user ->
                Long.valueOf(9L).equals(user.getId()) && Integer.valueOf(9).equals(user.getStatus())));
    }

    @Test
    @DisplayName("用户仍有其他角色时保持原状态")
    void shouldKeepUserStatusWhenOtherRolesRemain() {
        when(roleMapper.selectById(5L)).thenReturn(role(5L, "BIZ_USER", 1, 0));
        when(userRoleMapper.countByRoleAndUser(5L, 9L)).thenReturn(1);
        when(userRoleMapper.countByUserId(9L)).thenReturn(1);

        roleService.removeMember(5L, 9L);

        verify(userRoleMapper).deleteByRoleAndUser(5L, 9L);
        verify(userMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    @DisplayName("三员角色不可添加成员")
    void shouldRejectAddingMemberToProtectedRole() {
        when(roleMapper.selectById(2L)).thenReturn(role(2L, "SEC_ADMIN", 1, 1));

        assertThatThrownBy(() -> roleService.addMember(2L, 9L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不可调整");
        verify(userService, never()).grantRole(anyLong(), anyLong());
    }

    @Test
    @DisplayName("添加成员复用授权逻辑")
    void shouldAddMemberThroughGrant() {
        when(roleMapper.selectById(5L)).thenReturn(role(5L, "BIZ_USER", 1, 0));
        when(userMapper.selectById(9L)).thenReturn(new SysUser());
        when(userRoleMapper.countByRoleAndUser(5L, 9L)).thenReturn(0);

        roleService.addMember(5L, 9L);

        verify(userService).grantRole(9L, 5L);
    }

    @Test
    @DisplayName("批量状态变更拒绝包含三员角色")
    void shouldRejectBatchStatusWithProtectedRole() {
        when(roleMapper.selectBatchIds(List.of(1L, 2L)))
                .thenReturn(List.of(role(1L, "SYS_ADMIN", 1, 1), role(5L, "BIZ_USER", 1, 0)));

        assertThatThrownBy(() -> roleService.batchStatus(List.of(1L, 2L), 0))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("三员");
    }

    private SysRole role(Long id, String code, Integer status, Integer protectedFlag) {
        SysRole role = new SysRole();
        role.setId(id);
        role.setCode(code);
        role.setName(code);
        role.setStatus(status);
        role.setProtectedFlag(protectedFlag);
        return role;
    }
}
