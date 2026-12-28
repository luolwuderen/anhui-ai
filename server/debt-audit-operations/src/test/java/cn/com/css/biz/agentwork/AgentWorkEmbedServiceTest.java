package cn.com.css.biz.agentwork;

import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.AgentWorkEmbedSessionVO;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysDeptMapper;
import cn.com.css.system.mapper.SysParamMapper;
import cn.com.css.system.mapper.SysUserMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AgentWorkEmbedServiceTest {

    private static final String SECRET = "unit-test-secret";
    private static final Pattern TICKET_PATTERN = Pattern.compile("[?&]ticket=([^&]+)");

    private SysParamMapper paramMapper;
    private SysUserMapper userMapper;
    private SysDeptMapper deptMapper;
    private MockEnvironment environment;
    private AgentWorkEmbedService service;

    private LoginUser loginUser() {
        return new LoginUser(123L, "zhangsan", "张三", 9L, List.of(), List.of("workflow:design"));
    }

    @BeforeEach
    void setUp() {
        paramMapper = mock(SysParamMapper.class);
        userMapper = mock(SysUserMapper.class);
        deptMapper = mock(SysDeptMapper.class);
        environment = new MockEnvironment();
        when(paramMapper.selectParams(anyList())).thenReturn(List.<SysParam>of());
        service = new AgentWorkEmbedService(paramMapper, userMapper, deptMapper, environment);

        LoginUser principal = loginUser();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void disabledByDefaultReturnsNotReady() {
        AgentWorkEmbedSessionVO result = service.createSession(loginUser());

        assertThat(result.ready()).isFalse();
        assertThat(result.embedUrl()).isEmpty();
        assertThat(result.message()).contains("未启用");
    }

    @Test
    void enabledWithoutSecretReturnsConfigurationMessage() {
        environment.setProperty(AgentWorkEmbedService.KEY_ENABLED, "true");
        environment.setProperty(AgentWorkEmbedService.KEY_BASE_URL, "http://agentwork.example:3000/");

        AgentWorkEmbedSessionVO result = service.createSession(loginUser());

        assertThat(result.ready()).isFalse();
        assertThat(result.baseUrl()).isEqualTo("http://agentwork.example:3000");
        assertThat(result.message()).contains("密钥");
    }

    @Test
    void issuesSignedTicketWithStableUserMappingAndProfile() throws Exception {
        environment.setProperty(AgentWorkEmbedService.KEY_ENABLED, "true");
        environment.setProperty(AgentWorkEmbedService.KEY_BASE_URL,
                "http://agentwork.example:3000/szagent/");
        environment.setProperty(AgentWorkEmbedService.KEY_SECRET, SECRET);
        environment.setProperty(AgentWorkEmbedService.KEY_TTL, "60");

        AgentWorkEmbedSessionVO result = service.createSession(loginUser());

        assertThat(result.ready()).isTrue();
        assertThat(result.expiresIn()).isEqualTo(60);
        assertThat(result.embedUrl()).startsWith(
                "http://agentwork.example:3000/szagent/dashboard?embed=1&ticket=v1.");

        String ticket = extractTicket(result.embedUrl());
        assertThat(EmbedTicketCodec.verify(ticket, SECRET)).isTrue();
        assertThat(EmbedTicketCodec.verify(ticket, "wrong-secret")).isFalse();

        JsonNode payload = new ObjectMapper().readTree(EmbedTicketCodec.decodePayload(ticket));
        assertThat(payload.path("iss").asText()).isEqualTo("debt-audit");
        assertThat(payload.path("aud").asText()).isEqualTo("agentwork-embed");
        assertThat(payload.path("sub").asText()).isEqualTo("debt-audit-user-123");
        assertThat(payload.path("jti").asText()).isNotBlank();
        assertThat(payload.path("iat").asLong()).isGreaterThan(0);
        assertThat(payload.path("exp").asLong() - payload.path("iat").asLong()).isEqualTo(60);
        assertThat(payload.path("profile").path("name").asText()).isEqualTo("张三");
        assertThat(payload.path("profile").path("loginName").asText()).isEqualTo("zhangsan");
    }

    @Test
    void requestOriginBaseUsesForwardedHostForSameDomainProxy() {
        environment.setProperty(AgentWorkEmbedService.KEY_ENABLED, "true");
        environment.setProperty(AgentWorkEmbedService.KEY_BASE_URL,
                AgentWorkEmbedService.BASE_REQUEST_ORIGIN);
        environment.setProperty(AgentWorkEmbedService.KEY_SECRET, SECRET);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setScheme("http");
        request.addHeader("X-Forwarded-Proto", "http");
        request.addHeader("X-Forwarded-Host", "192.168.31.133:8081");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        AgentWorkEmbedSessionVO result = service.createSession(loginUser());

        assertThat(result.ready()).isTrue();
        assertThat(result.baseUrl()).isEqualTo("http://192.168.31.133:8081");
        assertThat(result.embedUrl()).startsWith(
                "http://192.168.31.133:8081/szagent/dashboard?embed=1&ticket=v1.");
    }

    @Test
    void clampsInvalidTtlIntoAllowedRange() {
        environment.setProperty(AgentWorkEmbedService.KEY_ENABLED, "true");
        environment.setProperty(AgentWorkEmbedService.KEY_BASE_URL, "http://agentwork.example:3000");
        environment.setProperty(AgentWorkEmbedService.KEY_SECRET, SECRET);
        environment.setProperty(AgentWorkEmbedService.KEY_TTL, "9999");

        AgentWorkEmbedSessionVO result = service.createSession(loginUser());

        assertThat(result.ready()).isTrue();
        assertThat(result.expiresIn()).isEqualTo(300);
    }

    private static String extractTicket(String url) {
        Matcher matcher = TICKET_PATTERN.matcher(url);
        assertThat(matcher.find()).isTrue();
        return URLDecoder.decode(matcher.group(1), StandardCharsets.UTF_8);
    }
}
