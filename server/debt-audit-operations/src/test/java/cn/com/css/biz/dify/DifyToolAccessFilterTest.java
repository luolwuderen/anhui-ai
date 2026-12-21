package cn.com.css.biz.dify;

import cn.com.css.system.audit.AuditService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class DifyToolAccessFilterTest {

    @Mock
    private AuditService auditService;

    private DifyToolAccessFilter filter;

    @BeforeEach
    void setUp() {
        filter = new DifyToolAccessFilter(auditService);
    }

    @Test
    @DisplayName("工具请求完成后写入状态审计，非工具路径跳过过滤")
    void shouldAuditToolRequests() throws Exception {
        ReflectionTestUtils.setField(filter, "rateLimitPerMinute", 600);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/dify/tools/rules");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        verify(auditService).record(eq("Dify工具接口"), eq("GET /api/dify/tools/rules"),
                eq("DifyToolAccessFilter"), eq("SUCCESS"), contains("status=200"));
    }

    @Test
    @DisplayName("超过固定窗口限额返回 429，不进入 Controller，并记录失败审计")
    void shouldRejectWhenRateLimitExceeded() throws Exception {
        ReflectionTestUtils.setField(filter, "rateLimitPerMinute", 1);
        FilterChain chain = mock(FilterChain.class);

        MockHttpServletRequest first = newRequest();
        MockHttpServletResponse firstResponse = new MockHttpServletResponse();
        filter.doFilter(first, firstResponse, chain);

        MockHttpServletRequest second = newRequest();
        MockHttpServletResponse secondResponse = new MockHttpServletResponse();
        filter.doFilter(second, secondResponse, chain);

        assertThat(firstResponse.getStatus()).isEqualTo(200);
        assertThat(secondResponse.getStatus()).isEqualTo(429);
        assertThat(secondResponse.getContentAsString()).contains("请求过于频繁");
        verify(chain, org.mockito.Mockito.times(1)).doFilter(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
        verify(auditService).record(eq("Dify工具接口"), eq("GET /api/dify/tools/rules"),
                eq("DifyToolAccessFilter"), eq("FAIL"), contains("reason=RATE_LIMITED"));
    }

    @Test
    @DisplayName("非 /api/dify/tools 路径不触发审计")
    void shouldSkipOtherPaths() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/projects/15");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        verify(auditService, never()).record(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());
    }

    private MockHttpServletRequest newRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/dify/tools/rules");
        request.setRemoteAddr("10.244.1.23");
        return request;
    }
}
