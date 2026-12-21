package cn.com.css.system.service;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.audit.component.SsoOAuth2Client;
import cn.com.css.system.audit.component.SsoTicketVerifier;
import cn.com.css.system.entity.SysSsoTicket;
import cn.com.css.system.entity.SysUser;
import cn.com.css.system.mapper.SysParamMapper;
import cn.com.css.system.mapper.SysSsoTicketMapper;
import cn.com.css.system.mapper.SysUserMapper;
import cn.com.css.system.service.impl.SsoServiceImpl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

@ExtendWith(MockitoExtension.class)
class SsoServiceTest {

    @Mock
    private SysSsoTicketMapper ticketMapper;
    @Mock
    private SysParamMapper paramMapper;
    @Mock
    private SysUserMapper userMapper;
    @Mock
    private AuditService auditService;
    @Mock
    private SsoTicketVerifier ticketVerifier;
    @Mock
    private SsoOAuth2Client oauth2Client;

    private final Map<String, String> params = new HashMap<>();

    private SsoServiceImpl service;

    @BeforeEach
    void setUp() {
        service = org.mockito.Mockito.spy(
                new SsoServiceImpl(ticketMapper, paramMapper, userMapper, auditService, ticketVerifier, oauth2Client));
        ReflectionTestUtils.setField(service, "sm4Key", "0123456789abcdeffedcba9876543210");
        ReflectionTestUtils.setField(service, "sm4Iv", "000102030405060708090a0b0c0d0e0f");
        ReflectionTestUtils.setField(service, "signSecret", "unit-test-secret");
        doAnswer(invocation -> {
            String key = invocation.getArgument(0);
            return params.getOrDefault(key, invocation.getArgument(1));
        }).when(service).param(anyString(), anyString());
        params.put("sso.mode", "MOCK");
        params.put("sso.ticket-ttl-seconds", "120");
    }

    @Test
    @DisplayName("签发票据后可通过回调换取登录账号，且票据只能使用一次")
    void shouldExchangeTicketOnlyOnce() {
        SysUser user = new SysUser();
        user.setId(1L);
        user.setUsername("admin");
        when(userMapper.selectOne(any())).thenReturn(user);
        AtomicReference<SysSsoTicket> holder = new AtomicReference<>();
        when(ticketMapper.insert(any(SysSsoTicket.class))).thenAnswer(invocation -> {
            holder.set(invocation.getArgument(0));
            return 1;
        });
        when(ticketMapper.selectOne(any())).thenAnswer(invocation -> holder.get());
        when(ticketMapper.update(any(), any())).thenReturn(1);

        var issued = service.issueMockTicket("admin");
        assertThat(issued.getTicket()).startsWith("ST-");
        assertThat(service.exchange(issued.getTicket())).isEqualTo("admin");

        holder.get().setUsed(1);
        assertThatThrownBy(() -> service.exchange(issued.getTicket()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已被使用");
    }

    @Test
    @DisplayName("票据载荷被篡改时签名校验失败")
    void shouldRejectTamperedPayload() {
        SysUser user = new SysUser();
        user.setId(1L);
        user.setUsername("admin");
        when(userMapper.selectOne(any())).thenReturn(user);
        AtomicReference<SysSsoTicket> holder = new AtomicReference<>();
        when(ticketMapper.insert(any(SysSsoTicket.class))).thenAnswer(invocation -> {
            holder.set(invocation.getArgument(0));
            return 1;
        });
        when(ticketMapper.selectOne(any())).thenAnswer(invocation -> holder.get());

        var issued = service.issueMockTicket("admin");
        String payload = holder.get().getPayload();
        String tampered = (payload.startsWith("ff") ? "ee" : "ff") + payload.substring(2);
        holder.get().setPayload(tampered);

        assertThatThrownBy(() -> service.exchange(issued.getTicket()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("签名");
    }

    @Test
    @DisplayName("生产 REDIRECT 模式下由平台校验接口换取账号并核销票据")
    void shouldExchangeRedirectTicketByRemoteVerify() {
        params.put("sso.mode", "REDIRECT");
        params.put("sso.verify-url", "https://sso.example.gov.cn/api/ticket/verify");
        params.put("sso.app-id", "debt-audit-ai");
        when(ticketMapper.selectOne(any())).thenReturn(null);
        when(ticketMapper.insert(any(SysSsoTicket.class))).thenReturn(1);
        when(ticketMapper.update(any(), any())).thenReturn(1);
        when(ticketVerifier.verify(anyString(), anyString(), anyString(), anyString(), anyInt()))
                .thenReturn("bizuser");

        assertThat(service.exchange("ST-PROD-001")).isEqualTo("bizuser");
        verify(ticketVerifier).verify(
                eq("https://sso.example.gov.cn/api/ticket/verify"),
                eq("debt-audit-ai"),
                eq("ST-PROD-001"),
                eq("username"),
                eq(5000));
    }

    @Test
    @DisplayName("生产 REDIRECT 模式未配置校验接口时拒绝登录")
    void shouldRejectRedirectWhenVerifyUrlMissing() {
        params.put("sso.mode", "REDIRECT");

        assertThatThrownBy(() -> service.exchange("ST-PROD-002"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未配置票据校验接口");
        verify(ticketVerifier, never()).verify(anyString(), anyString(), anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("生产 REDIRECT 模式下已核销票据再次回调被拒绝")
    void shouldRejectUsedRedirectTicket() {
        params.put("sso.mode", "REDIRECT");
        params.put("sso.verify-url", "https://sso.example.gov.cn/api/ticket/verify");
        SysSsoTicket used = new SysSsoTicket();
        used.setId(9L);
        used.setTicket("ST-PROD-003");
        used.setUsed(1);
        when(ticketMapper.selectOne(any())).thenReturn(used);

        assertThatThrownBy(() -> service.exchange("ST-PROD-003"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已被使用");
    }

    @Test
    @DisplayName("生产 REDIRECT 模式平台校验失败时不核销票据")
    void shouldNotConsumeTicketWhenRemoteVerifyFails() {
        params.put("sso.mode", "REDIRECT");
        params.put("sso.verify-url", "https://sso.example.gov.cn/api/ticket/verify");
        when(ticketMapper.selectOne(any())).thenReturn(null);
        when(ticketMapper.insert(any(SysSsoTicket.class))).thenReturn(1);
        when(ticketVerifier.verify(anyString(), anyString(), anyString(), anyString(), anyInt()))
                .thenThrow(new BizException("票据无效"));

        assertThatThrownBy(() -> service.exchange("ST-PROD-004"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("票据无效");
        verify(ticketMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("OAuth2 模式授权地址包含授权码参数与签名 state")
    void shouldBuildOAuth2AuthorizeUrl() {
        params.put("sso.mode", "OAUTH2");
        params.put("sso.oauth2.authorize-url", "https://sso.example.gov.cn/oauth2/authorize");
        params.put("sso.oauth2.client-id", "debt-audit-client");
        params.put("sso.oauth2.scope", "openid profile");
        params.put("sso.callback-url", "https://audit.example.gov.cn/sso/callback");

        var vo = service.authorize();

        assertThat(vo.getMode()).isEqualTo("OAUTH2");
        assertThat(vo.getAuthorizeUrl())
                .contains("response_type=code")
                .contains("client_id=debt-audit-client")
                .contains("redirect_uri=https%3A%2F%2Faudit.example.gov.cn%2Fsso%2Fcallback")
                .contains("state=")
                .contains("scope=openid+profile");
    }

    @Test
    @DisplayName("OAuth2 授权码登录：state 校验通过后换取统一身份账号")
    void shouldExchangeOAuth2Code() {
        params.put("sso.mode", "OAUTH2");
        params.put("sso.oauth2.token-url", "https://sso.example.gov.cn/oauth2/token");
        params.put("sso.callback-url", "https://audit.example.gov.cn/sso/callback");
        when(oauth2Client.exchange(any(SsoOAuth2Client.OAuth2Context.class))).thenReturn("bizuser");

        String state = service.buildState();

        assertThat(service.exchangeOAuth2("CODE-1", state)).isEqualTo("bizuser");
    }

    @Test
    @DisplayName("OAuth2 state 被篡改时拒绝登录")
    void shouldRejectTamperedState() {
        params.put("sso.mode", "OAUTH2");
        String state = service.buildState();
        String tampered = state.substring(0, state.length() - 1)
                + (state.endsWith("a") ? "b" : "a");

        assertThatThrownBy(() -> service.exchangeOAuth2("CODE", tampered))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("篡改");
    }

    @Test
    @DisplayName("OAuth2 state 超过有效期时拒绝登录")
    void shouldRejectExpiredState() {
        params.put("sso.mode", "OAUTH2");
        String raw = (System.currentTimeMillis() - 600_000L) + ".nonce";
        String state = raw + "." + cn.com.css.common.crypto.Sm3Util.hmacHex("unit-test-secret", raw);

        assertThatThrownBy(() -> service.exchangeOAuth2("CODE", state))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已过期");
    }

    @Test
    @DisplayName("OAuth2 模式下票据回调被拒绝")
    void shouldRejectTicketCallbackInOAuth2Mode() {
        params.put("sso.mode", "OAUTH2");

        assertThatThrownBy(() -> service.exchange("ST-1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("OAuth2");
    }
}
