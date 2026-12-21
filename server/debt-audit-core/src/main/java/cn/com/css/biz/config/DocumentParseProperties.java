package cn.com.css.biz.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 文档解析服务接入参数（T04-03/04/05/06/07）：
 * 独立 HTTP 文档解析服务（OCR / 版面分析 / 表格结构化 / 印章检测），
 * base-url 为空表示未接入，解析任务走本地兜底并在结果中标注“非真实解析”。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.ai.parse")
public class DocumentParseProperties {

    private String baseUrl = "";

    private String apiKey = "";

    /** 解析可能较慢，默认 30s */
    private int timeoutMs = 30000;

    /** 可选：透传给解析服务的模型/引擎标识，留空由服务端自选 */
    private String model = "";

    public boolean isConfigured() {
        return baseUrl != null && !baseUrl.isBlank();
    }
}
