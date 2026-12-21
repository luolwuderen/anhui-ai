package cn.com.css.biz.service.impl;

import cn.com.css.biz.ai.AiChatResult;
import cn.com.css.biz.ai.enums.AiChatScene;
import cn.com.css.biz.ai.AiModelGateway;
import cn.com.css.biz.ai.AiPromptDefaults;
import cn.com.css.biz.dto.AiAssistantRequest;
import cn.com.css.biz.dto.AiAssistantVO;
import cn.com.css.biz.dto.KbSearchResultVO;
import cn.com.css.biz.entity.BizAiPrompt;
import cn.com.css.biz.service.AiAssistantService;
import cn.com.css.biz.service.AiPromptService;
import cn.com.css.biz.service.KbService;
import cn.com.css.common.exception.BizException;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * {@link AiAssistantService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class AiAssistantServiceImpl implements AiAssistantService {

    private static final Logger log = LoggerFactory.getLogger(AiAssistantService.class);


    private static final int DEFAULT_TOP_K = 5;
    /** 拼装上下文的总字数上限，避免超长 prompt */
    private static final int CONTEXT_MAX_CHARS = 3000;

    private final KbService kbService;
    private final AiModelGateway gateway;
    private final AiPromptService promptService;

    @Override
    public AiAssistantVO ask(AiAssistantRequest request) {
        String query = request == null || request.getQuery() == null ? "" : request.getQuery().trim();
        if (query.isEmpty()) {
            throw new BizException("请输入提问内容");
        }
        long started = System.currentTimeMillis();
        List<KbSearchResultVO> citations = kbService.search(query,
                request.getLibId(), request.getTopK() == null ? DEFAULT_TOP_K : request.getTopK());

        AiAssistantVO vo = new AiAssistantVO();
        vo.setCitations(citations);
        vo.setTopScore(citations.isEmpty() ? null : citations.get(0).getScore());
        vo.setMethod(METHOD_RETRIEVAL);

        if (!gateway.isConfigured()) {
            vo.setDegraded(true);
            vo.setNotice(citations.isEmpty()
                    ? "未接入模型（app.ai.base-url 为空），且知识库未检索到相关内容，请补充知识库或配置模型后重试"
                    : "未接入模型（app.ai.base-url 为空），仅返回知识库检索片段，未生成答案");
            vo.setElapsedMs(System.currentTimeMillis() - started);
            return vo;
        }
        if (citations.isEmpty()) {
            vo.setDegraded(true);
            vo.setNotice("知识库未检索到相关内容，未调用模型生成答案，请补充材料或调整提问");
            vo.setElapsedMs(System.currentTimeMillis() - started);
            return vo;
        }
        try {
            AiChatResult result = gateway.chat(AiChatScene.QA,
                    promptService.systemPrompt(AiPromptDefaults.SCENE_QA, BizAiPrompt.VARIANT_DEFAULT),
                    userPrompt(query, citations));
            if (result.content() == null || result.content().isBlank()) {
                vo.setDegraded(true);
                vo.setNotice("模型未返回有效答案，仅返回检索片段");
            } else {
                vo.setAnswer(result.content());
                vo.setModel(result.model());
                vo.setMethod(METHOD_MODEL);
                vo.setDegraded(result.degraded());
                if (result.degraded()) {
                    vo.setNotice("模型通道已降级至备用模型 " + result.model() + "，答案仅供参考");
                }
            }
        } catch (RuntimeException e) {
            log.warn("AI 助手问答调用模型失败，降级为仅返回检索片段：{}", e.getMessage());
            vo.setDegraded(true);
            vo.setNotice("模型调用失败（" + e.getMessage() + "），仅返回检索片段，未生成答案");
        }
        vo.setElapsedMs(System.currentTimeMillis() - started);
        return vo;
    }

    /** 按 [1][2]… 编号拼装召回片段，超长截断；用户模板由提示词版本管理（T11-03）提供 */
    private String userPrompt(String query, List<KbSearchResultVO> citations) {
        StringBuilder context = new StringBuilder();
        for (int i = 0; i < citations.size(); i++) {
            KbSearchResultVO citation = citations.get(i);
            StringBuilder segment = new StringBuilder();
            segment.append('[').append(i + 1).append("] 《").append(citation.getDocName()).append('》');
            if (citation.getPageNo() != null) {
                segment.append(" 第 ").append(citation.getPageNo()).append(" 页");
            }
            if (citation.getSection() != null && !citation.getSection().isBlank()) {
                segment.append(' ').append(citation.getSection());
            }
            segment.append('\n').append(citation.getContent()).append('\n');
            if (context.length() + segment.length() > CONTEXT_MAX_CHARS) {
                break;
            }
            context.append(segment);
        }
        return promptService.userPrompt(AiPromptDefaults.SCENE_QA, BizAiPrompt.VARIANT_DEFAULT,
                Map.of("query", query, "context", context.toString()));
    }
}
