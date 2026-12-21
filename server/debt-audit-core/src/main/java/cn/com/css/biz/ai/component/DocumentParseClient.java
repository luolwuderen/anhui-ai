package cn.com.css.biz.ai.component;

import cn.com.css.biz.config.DocumentParseProperties;
import cn.com.css.biz.dto.DocumentParseResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 文档解析服务客户端（T04-03/04/05/06/07）：调用独立 HTTP 文档解析服务，
 * 一次性完成 OCR 文字识别、版面分析、表格结构化、印章检测，返回结构化结果。
 * 未配置 base-url 时调用方应走本地兜底；调用失败抛出 {@link RuntimeException} 由调用方降级。
 *
 * <p>请求契约（POST {base-url}/parse）：
 * <pre>
 * {
 *   "fileUrl": "文件访问地址",
 *   "fileName": "材料文件名",
 *   "fileType": "PDF/DOCX/XLSX/IMAGE/OFD",
 *   "parseRoute": "TEXT_LAYER/OCR/DOCX/XLSX/IMAGE/OFD",
 *   "model": "可选引擎标识",
 *   "options": {"ocr": true, "layout": true, "table": true, "seal": true}
 * }
 * </pre>
 * 响应契约：
 * <pre>
 * {
 *   "pageCount": 42, "tableCount": 8, "stampCount": 1, "textLength": 58620,
 *   "confidence": 0.97, "text": "全文文本",
 *   "blocks": [{"page":1,"section":"...","text":"...","type":"heading"}],
 *   "tables": [{"page":3,"rows":5,"cols":4,"html":"<table>...</table>"}],
 *   "seals": [{"page":2,"unitName":"...","matched":true,"geometry":{"x":100,"y":200,"w":120,"h":120}}]
 * }
 * </pre>
 */
@Component
public class DocumentParseClient {

    private final DocumentParseProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient client;

    public DocumentParseClient(DocumentParseProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getTimeoutMs()))
                // 解析服务（uvicorn）不接受 h2c 升级请求，会在升级时丢弃请求体返回 422，固定使用 HTTP/1.1
                .version(HttpClient.Version.HTTP_1_1)
                .build();
    }

    public boolean isConfigured() {
        return properties.isConfigured();
    }

    public DocumentParseResult parse(String fileUrl, String fileName, String fileType, String parseRoute) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("fileUrl", fileUrl);
        body.put("fileName", fileName);
        body.put("fileType", fileType);
        body.put("parseRoute", parseRoute);
        if (properties.getModel() != null && !properties.getModel().isBlank()) {
            body.put("model", properties.getModel().trim());
        }
        body.put("options", Map.of("ocr", true, "layout", true, "table", true, "seal", true));

        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(endpoint()))
                .timeout(Duration.ofMillis(properties.getTimeoutMs()))
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(write(body), StandardCharsets.UTF_8));
        if (properties.getApiKey() != null && !properties.getApiKey().isBlank()) {
            builder.header("Authorization", "Bearer " + properties.getApiKey().trim());
        }
        HttpResponse<String> response;
        try {
            response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("文档解析服务调用被中断", e);
        } catch (IOException e) {
            throw new IllegalStateException("文档解析服务调用失败：" + e.getMessage(), e);
        }
        if (response.statusCode() != 200) {
            throw new IllegalStateException("文档解析服务返回 HTTP " + response.statusCode());
        }
        return parseBody(response.body());
    }

    /** 响应体反序列化，包级可见以便单测覆盖契约解析（无需真实网络）。 */
    public DocumentParseResult parseBody(String body) {
        try {
            DocumentParseResult result = objectMapper.readValue(body, DocumentParseResult.class);
            result.setRawJson(body);
            return result;
        } catch (IOException e) {
            throw new IllegalStateException("文档解析服务返回不是合法 JSON", e);
        }
    }

    private String endpoint() {
        String base = properties.getBaseUrl().trim();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/parse";
    }

    private String write(Map<String, Object> body) {
        try {
            return objectMapper.writeValueAsString(body);
        } catch (IOException e) {
            throw new IllegalStateException("文档解析请求序列化失败", e);
        }
    }
}
