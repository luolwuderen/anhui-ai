package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * AI 助手提问请求：问题必填，可按知识库与召回条数限定检索范围。
 */
@Data
public class AiAssistantRequest {

    @NotBlank(message = "请输入提问内容")
    private String query;
    /** 限定检索的知识库 ID，为空时检索全部知识库 */
    private Long libId;
    /** 召回片段条数，默认 5，最大 20 */
    private Integer topK;
}
