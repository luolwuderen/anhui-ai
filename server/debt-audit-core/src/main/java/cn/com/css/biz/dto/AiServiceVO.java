package cn.com.css.biz.dto;

import lombok.Data;

/**
 * AI 服务配置展示对象：密钥只返回掩码，模型名与阈值按服务类型填充。
 */
@Data
public class AiServiceVO {

    private String code;
    private String name;
    private String baseUrl;
    private boolean apiKeyConfigured;
    private String apiKeyMasked;
    private boolean enabled;
    private boolean usable;
    /** 文档解析引擎标识 / 向量模型名 */
    private String model;
    private String classifyModel;
    private String sensitiveModel;
    private String multimodalModel;
    private Double threshold;
    /** 向量检索库集合名 */
    private String collection;
    /** 向量检索库维度 */
    private Integer dimension;
}
