package cn.com.css.biz.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 向量检索库参数（Milvus 2.4+ RESTful API，默认 19530 端口）：
 * 未配置 base-url 时 {@code VectorIndexClient#isConfigured()} 为 false，
 * 知识库检索回落库表内余弦计算，不得伪造向量召回结果。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.ai.milvus")
public class MilvusProperties {

    /** 向量库地址（如 http://host:19530），空 = 未接入 */
    private String baseUrl = "";

    /** 鉴权令牌（Milvus token 鉴权时填写，留空表示未开启鉴权） */
    private String apiKey = "";

    /** 片段向量集合名 */
    private String collection = "debt_audit_kb";

    /** 向量维度，需与文本向量服务输出一致（bge-small-zh 为 512） */
    private int dimension = 512;

    private int timeoutMs = 3000;

    public boolean isConfigured() {
        return baseUrl != null && !baseUrl.isBlank()
                && collection != null && !collection.isBlank();
    }
}
