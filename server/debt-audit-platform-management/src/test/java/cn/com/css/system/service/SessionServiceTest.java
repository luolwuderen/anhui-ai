package cn.com.css.system.service;

import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.dto.UserSessionVO;
import cn.com.css.system.entity.SysUserSession;
import cn.com.css.system.mapper.SysUserSessionMapper;
import cn.com.css.system.service.impl.SessionServiceImpl;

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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

@ExtendWith(MockitoExtension.class)
class SessionServiceTest {

    @Mock
    private SysUserSessionMapper sessionMapper;

    private SessionService sessionService;

    @BeforeEach
    void setUp() {
        sessionService = new SessionServiceImpl(sessionMapper);
    }

    @Test
    @DisplayName("会话分页返回账号与登录终端信息")
    void shouldPageSessions() {
        UserSessionVO vo = new UserSessionVO();
        vo.setId(21L);
        vo.setUsername("admin");
        vo.setIp("10.0.0.8");
        Page<UserSessionVO> page = new Page<>();
        page.setTotal(1);
        page.setRecords(List.of(vo));
        when(sessionMapper.selectSessionPage(any(), any(), any(), any(), any())).thenReturn(page);

        PageResult<UserSessionVO> result = sessionService.page(new PageQuery(), "admin", null, null, 1);

        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getRecords().get(0).getUsername()).isEqualTo("admin");
    }

    @Test
    @DisplayName("按主键强制下线写入状态与下线时间")
    void shouldRevokeById() {
        SysUserSession session = new SysUserSession();
        session.setId(21L);
        session.setStatus(1);
        when(sessionMapper.selectById(21L)).thenReturn(session);

        sessionService.revokeById(21L);

        verify(sessionMapper).updateById(org.mockito.ArgumentMatchers.<SysUserSession>argThat(update ->
                Integer.valueOf(0).equals(update.getStatus()) && update.getLogoutTime() != null));
    }

    @Test
    @DisplayName("已下线会话重复下线时提示")
    void shouldRejectOfflineSession() {
        SysUserSession session = new SysUserSession();
        session.setId(21L);
        session.setStatus(0);
        when(sessionMapper.selectById(21L)).thenReturn(session);

        assertThatThrownBy(() -> sessionService.revokeById(21L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已下线");
        verify(sessionMapper, never()).updateById(any(SysUserSession.class));
    }

    @Test
    @DisplayName("会话不存在时提示")
    void shouldRejectMissingSession() {
        when(sessionMapper.selectById(99L)).thenReturn(null);

        assertThatThrownBy(() -> sessionService.revokeById(99L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("会话不存在");
    }
}
