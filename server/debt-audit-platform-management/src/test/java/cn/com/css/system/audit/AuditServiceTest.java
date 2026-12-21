package cn.com.css.system.audit;

import cn.com.css.auth.LoginUser;
import cn.com.css.system.audit.impl.AuditServiceImpl;
import cn.com.css.system.entity.SysAuditLog;
import cn.com.css.system.mapper.SysAuditLogMapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

    @Mock
    private SysAuditLogMapper auditLogMapper;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @DisplayName("审计日志串联前一哈希并记录用户与代理 IP")
    void shouldRecordHashChainAndClientIp() {
        AuditService service = new AuditServiceImpl(auditLogMapper);
        SysAuditLog last = new SysAuditLog();
        last.setHash("prev-hash");
        when(auditLogMapper.selectOne(any(Wrapper.class))).thenReturn(last);
        login(1L, "admin");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Forwarded-For", "10.1.2.3, 10.0.0.1");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        service.record("任务管理", "新建任务", "task:1", "SUCCESS", "创建审核任务");

        ArgumentCaptor<SysAuditLog> captor = ArgumentCaptor.forClass(SysAuditLog.class);
        verify(auditLogMapper).insert(captor.capture());
        SysAuditLog saved = captor.getValue();
        assertThat(saved.getPrevHash()).isEqualTo("prev-hash");
        assertThat(saved.getHash()).hasSize(64).isNotEqualTo("prev-hash");
        assertThat(saved.getUserId()).isEqualTo(1L);
        assertThat(saved.getUsername()).isEqualTo("admin");
        assertThat(saved.getModule()).isEqualTo("任务管理");
        assertThat(saved.getAction()).isEqualTo("新建任务");
        assertThat(saved.getIp()).isEqualTo("10.1.2.3");
        assertThat(saved.getCreateTime()).isNotNull();
    }

    @Test
    @DisplayName("未认证且无请求上下文时使用匿名与空 IP，首条哈希以 GENESIS 起始")
    void shouldFallbackToAnonymousAndGenesis() {
        AuditService service = new AuditServiceImpl(auditLogMapper);
        when(auditLogMapper.selectOne(any(Wrapper.class))).thenReturn(null);

        service.record("认证", "登录失败", "admin", "FAIL", "");

        ArgumentCaptor<SysAuditLog> captor = ArgumentCaptor.forClass(SysAuditLog.class);
        verify(auditLogMapper).insert(captor.capture());
        SysAuditLog saved = captor.getValue();
        assertThat(saved.getPrevHash()).isEqualTo("GENESIS");
        assertThat(saved.getUsername()).isEqualTo("anonymous");
        assertThat(saved.getUserId()).isNull();
        assertThat(saved.getIp()).isEmpty();
    }

    @Test
    @DisplayName("审计写入异常不影响主业务")
    void shouldSwallowWriteFailure() {
        AuditService service = new AuditServiceImpl(auditLogMapper);
        when(auditLogMapper.selectOne(any(Wrapper.class))).thenThrow(new RuntimeException("db down"));

        assertThatCode(() -> service.record("任务管理", "发布任务", "task:1", "SUCCESS", ""))
                .doesNotThrowAnyException();
        verify(auditLogMapper, never()).insert(any(SysAuditLog.class));
    }

    private void login(Long userId, String username) {
        LoginUser user = new LoginUser(userId, username, "张伟", 3L,
                new ArrayList<>(List.of("SYS_ADMIN")), new ArrayList<>());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }
}
