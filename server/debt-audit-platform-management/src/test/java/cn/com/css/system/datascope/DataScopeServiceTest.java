package cn.com.css.system.datascope;

import cn.com.css.auth.LoginUser;
import cn.com.css.system.datascope.service.impl.DataScopeServiceImpl;
import cn.com.css.system.datascope.service.DataScopeService;
import cn.com.css.system.entity.SysDept;
import cn.com.css.system.mapper.SysDeptMapper;
import cn.com.css.system.mapper.SysRoleMapper;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

@ExtendWith(MockitoExtension.class)
class DataScopeServiceTest {

    @Mock
    private SysRoleMapper roleMapper;
    @Mock
    private SysDeptMapper deptMapper;

    private DataScopeService dataScopeService;

    @BeforeEach
    void setUp() {
        dataScopeService = new DataScopeServiceImpl(roleMapper, deptMapper);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("无认证上下文时不过滤，且不查角色")
    void shouldNotFilterWithoutAuthentication() {
        DataScopeFilter filter = dataScopeService.resolveCurrent();

        assertThat(filter.unrestricted()).isTrue();
        verifyNoInteractions(roleMapper, deptMapper);
    }

    @Test
    @DisplayName("任一角色为 ALL 时不过滤")
    void shouldNotFilterWhenAnyRoleIsAll() {
        loginAs(4L, 2L);
        when(roleMapper.selectDataScopesByUserId(4L)).thenReturn(List.of("DEPT", "ALL"));

        DataScopeFilter filter = dataScopeService.resolveCurrent();

        assertThat(filter.unrestricted()).isTrue();
        verifyNoInteractions(deptMapper);
    }

    @Test
    @DisplayName("DEPT 只限制本部门，不需要展开子树")
    void shouldLimitToOwnDept() {
        loginAs(4L, 2L);
        when(roleMapper.selectDataScopesByUserId(4L)).thenReturn(List.of("DEPT"));

        DataScopeFilter filter = dataScopeService.resolveCurrent();

        assertThat(filter.unrestricted()).isFalse();
        assertThat(filter.deptIds()).containsExactly(2L);
        assertThat(filter.selfUserId()).isNull();
        verifyNoInteractions(deptMapper);
    }

    @Test
    @DisplayName("DEPT_AND_CHILD 递归展开部门子树")
    void shouldExpandDeptSubtree() {
        loginAs(1L, 1L);
        when(roleMapper.selectDataScopesByUserId(1L)).thenReturn(List.of("DEPT_AND_CHILD"));
        when(deptMapper.selectList(isNull())).thenReturn(List.of(
                dept(1L, 0L),
                dept(2L, 1L),
                dept(3L, 1L),
                dept(4L, 2L),
                dept(6L, 0L)));

        DataScopeFilter filter = dataScopeService.resolveCurrent();

        assertThat(filter.unrestricted()).isFalse();
        assertThat(filter.deptIds()).containsExactlyInAnyOrder(1L, 2L, 3L, 4L);
        assertThat(filter.selfUserId()).isNull();
    }

    @Test
    @DisplayName("SELF 只按当前用户过滤")
    void shouldLimitToSelf() {
        loginAs(4L, 2L);
        when(roleMapper.selectDataScopesByUserId(4L)).thenReturn(List.of("SELF"));

        DataScopeFilter filter = dataScopeService.resolveCurrent();

        assertThat(filter.unrestricted()).isFalse();
        assertThat(filter.deptIds()).isEmpty();
        assertThat(filter.selfUserId()).isEqualTo(4L);
        verifyNoInteractions(deptMapper);
    }

    @Test
    @DisplayName("多角色取并集：部门 + 本人")
    void shouldMergeMultipleScopes() {
        loginAs(4L, 2L);
        when(roleMapper.selectDataScopesByUserId(4L)).thenReturn(List.of("DEPT", "SELF"));

        DataScopeFilter filter = dataScopeService.resolveCurrent();

        assertThat(filter.deptIds()).containsExactly(2L);
        assertThat(filter.selfUserId()).isEqualTo(4L);
    }

    @Test
    @DisplayName("无角色时按本人兜底")
    void shouldFallbackToSelfWhenNoRole() {
        loginAs(4L, 2L);
        when(roleMapper.selectDataScopesByUserId(4L)).thenReturn(List.of());

        DataScopeFilter filter = dataScopeService.resolveCurrent();

        assertThat(filter.unrestricted()).isFalse();
        assertThat(filter.deptIds()).isEmpty();
        assertThat(filter.selfUserId()).isEqualTo(4L);
    }

    private void loginAs(Long userId, Long deptId) {
        LoginUser user = new LoginUser();
        user.setUserId(userId);
        user.setUsername("user" + userId);
        user.setRealName("用户" + userId);
        user.setDeptId(deptId);
        user.setRoles(List.of("ROLE"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    private SysDept dept(Long id, Long parentId) {
        SysDept dept = new SysDept();
        dept.setId(id);
        dept.setParentId(parentId);
        return dept;
    }
}
