package cn.com.css.biz.agentwork;

import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.AgentWorkEmbedSessionVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AgentWorkEmbedControllerTest {

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void returnsEmbedSessionForCurrentUser() throws Exception {
        LoginUser user = new LoginUser(7L, "lisi", "李四", 3L, List.of(),
                List.of("workflow:design"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));

        AgentWorkEmbedService service = mock(AgentWorkEmbedService.class);
        when(service.createSession(any(LoginUser.class))).thenReturn(
                new AgentWorkEmbedSessionVO(true,
                        "http://agentwork.example/szagent/dashboard?embed=1&ticket=v1.test.sig",
                        "http://agentwork.example", 60, null));

        MockMvc mockMvc = MockMvcBuilders
                .standaloneSetup(new AgentWorkEmbedController(service))
                .build();

        mockMvc.perform(post("/api/agentwork/embed-session"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.ready").value(true))
                .andExpect(jsonPath("$.data.embedUrl").value(
                        "http://agentwork.example/szagent/dashboard?embed=1&ticket=v1.test.sig"));
    }
}
