package cn.com.css.system.service;

import cn.com.css.auth.provider.AuthorityProvider;
import cn.com.css.system.mapper.SysMenuMapper;
import cn.com.css.system.mapper.SysRoleMapper;
import cn.com.css.system.provider.DbAuthorityProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DbAuthorityProviderTest {

    @Mock
    private SysRoleMapper roleMapper;
    @Mock
    private SysMenuMapper menuMapper;

    @Test
    @DisplayName("按用户实时读取角色编码与权限点")
    void shouldLoadLatestRolesAndPerms() {
        when(roleMapper.selectCodesByUserId(4L)).thenReturn(List.of("BIZ_USER", "SYS_ADMIN"));
        when(menuMapper.selectPermsByUserId(4L)).thenReturn(List.of("task:list", "task:create"));

        AuthorityProvider.Snapshot snapshot = new DbAuthorityProvider(roleMapper, menuMapper).load(4L);

        assertThat(snapshot.roles()).containsExactly("BIZ_USER", "SYS_ADMIN");
        assertThat(snapshot.perms()).containsExactly("task:list", "task:create");
    }
}
