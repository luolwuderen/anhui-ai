package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

/**
 * AI 助手问答结果：答案 + 知识库引用片段。
 * 未接入模型、检索为空或模型调用失败时降级为「仅检索片段」，此时 answer 为空且 degraded=true，并由 notice 标注原因。
 */
@Data
public class AiAssistantVO {

    /** 模型生成的答案；降级时为空（不伪造答案） */
    private String answer;
    /** 知识库引用片段，按相关度倒序 */
    private List<KbSearchResultVO> citations;
    /** 问答方式：RAG_MODEL 检索增强生成 / RETRIEVAL_ONLY 仅返回检索片段 */
    private String method;
    /** 实际应答模型，仅 RAG_MODEL 时有值 */
    private String model;
    /** 最高召回得分（0~1），无召回时为空 */
    private Double topScore;
    private boolean degraded;
    /** 降级原因或提示，正常时为空 */
    private String notice;
    private Long elapsedMs;
}
