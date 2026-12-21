package cn.com.css.biz.service;

import cn.com.css.biz.dto.AiAssistantRequest;
import cn.com.css.biz.dto.AiAssistantVO;

/**
 * M7 AI 助手问答：知识库混合检索召回片段 → 拼装上下文交给 {@link AiModelGateway}（场景 QA）生成答案。
 * 未接入模型、检索为空或模型调用异常时降级为「仅返回检索片段」，并在 notice 中标注原因，不伪造模型输出。
 */
public interface AiAssistantService {

    /** 问答方式：检索增强生成 */
    public static final String METHOD_MODEL = "RAG_MODEL";

    /** 问答方式：未接入模型 / 无召回 / 调用失败，仅返回检索片段 */
    public static final String METHOD_RETRIEVAL = "RETRIEVAL_ONLY";

    AiAssistantVO ask(AiAssistantRequest request);
}
