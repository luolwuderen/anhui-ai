package cn.com.css.system.service;

import cn.com.css.auth.service.JwtService;
import cn.com.css.auth.LoginUser;
import cn.com.css.system.dto.LoginResponse;
import cn.com.css.system.entity.SysDept;
import cn.com.css.system.mapper.SysDeptMapper;
import cn.com.css.system.mapper.SysLoginLogMapper;
import cn.com.css.system.mapper.SysMenuMapper;
import cn.com.css.system.mapper.SysRoleMapper;
import cn.com.css.system.mapper.SysUserMapper;
import cn.com.css.system.service.impl.AuthServiceImpl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.List;

@ExtendWith(MockitoExtension.class)
class AuthServiceAuthorityTest {

    @Mock
    private SysUserMapper userMapper;
    @Mock
    private SysDeptMapper deptMapper;
    @Mock
    private SysRoleMapper roleMapper;
    @Mock
    private SysMenuMapper menuMapper;
    @Mock
    private SysLoginLogMapper loginLogMapper;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtService jwtService;
    @Mock
    private SecurityPolicyService securityPolicyService;
    @Mock
    private CaptchaService captchaService;
    @Mock
    private SessionService sessionService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthServiceImpl(userMapper, deptMapper, roleMapper, menuMapper,
                loginLogMapper, passwordEncoder, jwtService, securityPolicyService,
                captchaService, sessionService);
    }

    @Test
    @DisplayName("当前用户接口返回库中最新角色与权限点，而非令牌内的旧授权")
    void shouldReturnLatestRolesAndPerms() {
        LoginUser tokenUser = new LoginUser(4L, "bizuser", "张伟", 3L,
                List.of("BIZ_USER"), List.of("home:view"));
        when(roleMapper.selectCodesByUserId(4L)).thenReturn(List.of("BIZ_USER", "SYS_ADMIN"));
        when(roleMapper.selectNamesByUserId(4L)).thenReturn(List.of("系统管理员", "业务用户"));
        when(menuMapper.selectPermsByUserId(4L)).thenReturn(List.of("task:list", "task:create"));
        SysDept dept = new SysDept();
        dept.setId(3L);
        dept.setName("预算处");
        when(deptMapper.selectById(3L)).thenReturn(dept);

        LoginResponse response = authService.currentUser(tokenUser);

        assertThat(response.getRoles()).containsExactly("BIZ_USER", "SYS_ADMIN");
        assertThat(response.getRoleNames()).containsExactly("系统管理员", "业务用户");
        assertThat(response.getPerms()).containsExactly("task:list", "task:create");
        assertThat(response.getUser().getDeptName()).isEqualTo("预算处");
    }
}
