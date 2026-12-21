package cn.com.css.biz.service;

import cn.com.css.auth.LoginUser;
import cn.com.css.biz.entity.BizKbLib;
import cn.com.css.biz.mapper.BizKbLibMapper;
import cn.com.css.biz.mapper.BizProjectMemberMapper;
import cn.com.css.biz.service.impl.KbVisibilityServiceImpl;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.mapper.SysUserRoleMapper;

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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.util.List;

@ExtendWith(MockitoExtension.class)
class KbVisibilityServiceTest {

    @Mock
    private BizKbLibMapper libMapper;
    @Mock
    private BizProjectMemberMapper projectMemberMapper;
    @Mock
    private SysUserRoleMapper userRoleMapper;

    private KbVisibilityService service;

    @BeforeEach
    void setUp() {
        service = new KbVisibilityServiceImpl(libMapper, projectMemberMapper, userRoleMapper);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void login(long userId) {
        LoginUser user = new LoginUser(userId, "u" + userId, "用户" + userId, 1L,
                List.of("BIZ_USER"), List.of());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    @Test
    @DisplayName("全局库对所有登录用户可见")
    void shouldAllowGlobalLib() {
        login(9L);
        lenient().when(userRoleMapper.selectRoleCodes(9L)).thenReturn(List.of("BIZ_USER"));

        assertThat(service.canSee(projectLib(1L, null))).isFalse();
        assertThat(service.canSee(globalLib(2L))).isTrue();
    }

    @Test
    @DisplayName("项目库仅项目成员可见")
    void shouldRestrictProjectLibToMembers() {
        login(9L);
        when(userRoleMapper.selectRoleCodes(9L)).thenReturn(List.of("BIZ_USER"));
        when(projectMemberMapper.selectProjectIdsByUserId(9L)).thenReturn(List.of(100L));

        assertThat(service.canSee(projectLib(1L, 100L))).isTrue();
        assertThat(service.canSee(projectLib(2L, 200L))).isFalse();
        assertThatThrownBy(() -> service.requireVisible(projectLib(2L, 200L)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("无权访问");
    }

    @Test
    @DisplayName("三员角色可见全部知识库")
    void shouldAllowAdmins() {
        login(1L);
        when(userRoleMapper.selectRoleCodes(1L)).thenReturn(List.of("SYS_ADMIN"));

        assertThat(service.isAdmin()).isTrue();
        assertThat(service.canSee(projectLib(2L, 200L))).isTrue();
        assertThat(service.visibleLibIdsOrNull()).isNull();
    }

    @Test
    @DisplayName("无登录态时仅全局库可见，不抛未认证异常")
    void shouldOnlyAllowGlobalWithoutLogin() {
        assertThat(service.currentUserId()).isNull();
        assertThat(service.canSee(globalLib(1L))).isTrue();
        assertThat(service.canSee(projectLib(2L, 100L))).isFalse();
    }

    @Test
    @DisplayName("可见库集合变化时缓存作用域随之变化")
    void shouldChangeCacheScopeWithVisibleProjects() {
        login(9L);
        when(userRoleMapper.selectRoleCodes(9L)).thenReturn(List.of("BIZ_USER"));
        when(libMapper.selectList(any())).thenReturn(List.of(globalLib(1L), projectLib(2L, 100L)));
        when(projectMemberMapper.selectProjectIdsByUserId(9L)).thenReturn(List.of(100L));

        String first = service.cacheScopeKey();

        when(libMapper.selectList(any())).thenReturn(List.of(globalLib(1L), projectLib(2L, 100L)));
        when(projectMemberMapper.selectProjectIdsByUserId(9L)).thenReturn(List.of());
        String second = service.cacheScopeKey();

        assertThat(first).isEqualTo("[1, 2]");
        assertThat(second).isEqualTo("[1]");
        assertThat(second).isNotEqualTo(first);
    }

    private BizKbLib globalLib(Long id) {
        BizKbLib lib = new BizKbLib();
        lib.setId(id);
        lib.setScope(KbVisibilityService.SCOPE_GLOBAL);
        return lib;
    }

    private BizKbLib projectLib(Long id, Long projectId) {
        BizKbLib lib = new BizKbLib();
        lib.setId(id);
        lib.setScope(KbVisibilityService.SCOPE_PROJECT);
        lib.setProjectId(projectId);
        return lib;
    }
}
