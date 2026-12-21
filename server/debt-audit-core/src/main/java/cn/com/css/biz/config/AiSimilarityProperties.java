package cn.com.css.biz.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 文本相似度服务参数（T05-17）：bge-small-zh 走 OpenAI 兼容 /embeddings；
 * 未配置 base-url 时退化为本地编辑距离，保证指标一致性校验始终可用。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.ai.similarity")
public class AiSimilarityProperties {

    /** 语义向量服务地址（OpenAI 兼容，如 http://host:8000/v1），空 = 未接入 */
    private String baseUrl = "";

    private String apiKey = "";

    /** 向量模型名称 */
    private String model = "bge-small-zh";

    /** 判定一致的默认阈值（可被请求覆盖） */
    private double threshold = 0.82;

    private int timeoutMs = 3000;

    /** 参与比对的单段文本最大字符数，超出截断，避免编辑距离退化 */
    private int maxLength = 2000;

    public boolean isConfigured() {
        return baseUrl != null && !baseUrl.isBlank();
    }
}
