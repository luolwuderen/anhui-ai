package cn.com.css.system.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.system.datascope.DataScopeFilter;
import cn.com.css.system.datascope.service.DataScopeService;
import cn.com.css.system.dto.UserVO;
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

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceDataScopeTest {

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
    @DisplayName("非全量范围时手机号脱敏")
    void shouldMaskPhoneWhenScopeRestricted() {
        mockPage(List.of(user(4L, "13800000004")));
        when(dataScopeService.resolveCurrent()).thenReturn(new DataScopeFilter(false, Set.of(2L), null));

        PageResult<UserVO> result = userService.page(new PageQuery(), null, null, null, null, null, null);

        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getRecords().get(0).getPhone()).isEqualTo("138****0004");
    }

    @Test
    @DisplayName("ALL 范围时手机号保持原样")
    void shouldKeepPhoneWhenScopeIsAll() {
        mockPage(List.of(user(4L, "13800000004")));
        when(dataScopeService.resolveCurrent()).thenReturn(DataScopeFilter.all());

        PageResult<UserVO> result = userService.page(new PageQuery(), null, null, null, null, null, null);

        assertThat(result.getRecords().get(0).getPhone()).isEqualTo("13800000004");
    }

    @Test
    @DisplayName("号码为空或过短时原样返回")
    void shouldKeepInvalidPhoneAsIs() {
        mockPage(Arrays.asList(user(4L, null), user(5L, "123")));
        when(dataScopeService.resolveCurrent()).thenReturn(new DataScopeFilter(false, Set.of(2L), null));

        PageResult<UserVO> result = userService.page(new PageQuery(), null, null, null, null, null, null);

        assertThat(result.getRecords().get(0).getPhone()).isNull();
        assertThat(result.getRecords().get(1).getPhone()).isEqualTo("123");
    }

    private void mockPage(List<UserVO> records) {
        Page<UserVO> page = new Page<>();
        page.setTotal(records.size());
        page.setRecords(records);
        when(userMapper.selectUserPage(any(), any(), any(), any(), any(), any(), anyBoolean())).thenReturn(page);
    }

    private UserVO user(Long id, String phone) {
        UserVO user = new UserVO();
        user.setId(id);
        user.setPhone(phone);
        return user;
    }
}
