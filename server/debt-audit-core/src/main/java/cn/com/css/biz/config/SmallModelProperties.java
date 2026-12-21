package cn.com.css.biz.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 解析小模型接入参数（T04-19/20/21）：
 * 2×910B 节点以 vLLM 提供 OpenAI 兼容接口，未配置 base-url 时全部走本地规则/低置信转人工。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.ai.small-model")
public class SmallModelProperties {

    private String baseUrl = "";

    private String apiKey = "";

    /** ERNIE 3.0 Tiny：文档分类 */
    private String classifyModel = "ERNIE-3.0-Tiny";

    /** ERNIE 3.0 Tiny：敏感词语义命中 */
    private String sensitiveModel = "ERNIE-3.0-Tiny";

    /** Qwen2.5-VL-3B：图表页与章面理解 */
    private String multimodalModel = "Qwen2.5-VL-3B";

    private int timeoutMs = 8000;

    /** 低于该置信度转人工确认 */
    private double confidenceThreshold = 0.75;

    public boolean isConfigured() {
        return baseUrl != null && !baseUrl.isBlank();
    }
}
