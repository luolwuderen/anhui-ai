package cn.com.css.biz.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 平台托管模型接入参数。
 * 支持 DeepSeek / Qwen 两家 OpenAI 兼容供应商：地址、凭据与三档模型名可按供应商配置，
 * 并可用环境变量注入；运行期实际生效值以「模型接入」页保存的数据库配置优先。
 * 旧字段（base-url / api-key / fast-model / main-model / review-model）保留为单通道兜底。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.ai")
public class AiModelProperties {

    /** 平台 OpenAI 兼容地址，如 https://host/v1（单通道兜底） */
    private String baseUrl = "";

    /** 接入凭据（Authorization: Bearer，单通道兜底） */
    private String apiKey = "";

    private int connectTimeoutMs = 5000;

    /** 非流式调用超时，接口文档要求 ≥120 秒 */
    private int requestTimeoutMs = 120000;

    /** 流式调用超时，接口文档要求 ≥300 秒 */
    private int streamTimeoutMs = 300000;

    /** 快通道模型（片段/指标/报告/问答/相似度） */
    private String fastModel = "Qwen3.5";

    /** 主力研判模型 */
    private String mainModel = "Qwen3-235B-A22B";

    /** 高风险复核模型（开思考） */
    private String reviewModel = "DeepSeek-v4";

    /** 未显式指定时的默认供应商编码 */
    private String defaultProvider = "deepseek";

    /** 分供应商接入参数：key 为 deepseek / qwen */
    private Map<String, ProviderProperties> providers = new LinkedHashMap<>();

    private int maxTokens = 2400;

    private double temperature = 0.2;

    /** 是否把用量写入 biz_ai_usage */
    private boolean recordUsage = true;

    public boolean isConfigured() {
        return baseUrl != null && !baseUrl.isBlank();
    }

    public String modelOf(String modelKey) {
        return switch (modelKey == null ? "fast" : modelKey) {
            case "main" -> mainModel;
            case "review" -> reviewModel;
            default -> fastModel;
        };
    }

    /** 单个供应商的接入参数。 */
    @Data
    public static class ProviderProperties {
        private String baseUrl = "";
        private String apiKey = "";
        private String fastModel = "";
        private String mainModel = "";
        private String reviewModel = "";
    }
}
