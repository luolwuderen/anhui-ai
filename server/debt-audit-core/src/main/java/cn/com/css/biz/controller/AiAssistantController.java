package cn.com.css.biz.controller;

import cn.com.css.biz.dto.AiAssistantRequest;
import cn.com.css.biz.dto.AiAssistantVO;
import cn.com.css.biz.service.AiAssistantService;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * M7 AI 助手问答：知识库检索增强问答，未接入模型时降级返回检索片段。
 */
@RestController
@RequestMapping("/api/ai/assistant")
@RequiredArgsConstructor
public class AiAssistantController {

    private final AiAssistantService assistantService;

    @PostMapping("/ask")
    @AuditLog(module = "AI 助手", action = "知识库问答")
    @PreAuthorize("hasAuthority('kb:list')")
    public Result<AiAssistantVO> ask(@Valid @RequestBody AiAssistantRequest request) {
        return Result.ok(assistantService.ask(request));
    }
}
