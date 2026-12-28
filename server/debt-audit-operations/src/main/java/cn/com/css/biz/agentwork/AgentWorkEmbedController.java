package cn.com.css.biz.agentwork;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.AgentWorkEmbedSessionVO;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 工作流应用（AgentWork Portal）嵌入会话签发。
 */
@RestController
@RequestMapping("/api/agentwork")
@RequiredArgsConstructor
public class AgentWorkEmbedController {

    private final AgentWorkEmbedService embedService;

    @PostMapping("/embed-session")
    @PreAuthorize("hasAuthority('workflow:design')")
    @AuditLog(module = "工作流应用嵌入", action = "签发免登票据")
    public Result<AgentWorkEmbedSessionVO> createEmbedSession() {
        LoginUser user = CurrentUserHolder.get();
        return Result.ok(embedService.createSession(user));
    }
}
