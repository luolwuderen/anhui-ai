package cn.com.css.biz.dto;

import lombok.Data;

/**
 * AI 服务配置保存请求：apiKey 留空表示保持原密钥不变。
 */
@Data
public class AiServiceSaveRequest {

    private String baseUrl;
    private String apiKey;
    private Boolean enabled;
    private String model;
    private String classifyModel;
    private String sensitiveModel;
    private String multimodalModel;
    private Double threshold;
    /** 向量检索库集合名 */
    private String collection;
    /** 向量检索库维度，需与向量模型输出一致 */
    private Integer dimension;
}
