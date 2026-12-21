package cn.com.css.biz.dify;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Dify 工作流 API 客户端：只做 HTTP、鉴权与错误分类，不做业务映射。
 * 阻塞模式调用 {@code POST {apiRoot}/workflows/run}，连通性探测使用 {@code GET {apiRoot}/parameters}。
 */
@Component
public class DifyWorkflowClient {

    private static final Logger log = LoggerFactory.getLogger(DifyWorkflowClient.class);
    private static final int BODY_SNIPPET_LIMIT = 300;

    private final ObjectMapper objectMapper;
    private final HttpClient client;

    public DifyWorkflowClient(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    /** 运行工作流（阻塞模式）：调用方拿到 Dify 原始响应后自行落库。 */
    public JsonNode runWorkflow(DifyConfig config, Map<String, Object> inputs) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("inputs", inputs == null ? Map.of() : inputs);
        body.put("response_mode", "blocking");
        body.put("user", config.user());
        return post(config, "/workflows/run", body);
    }

    /** 应用参数（含输入表单定义）：用于连通性与密钥有效性检查。 */
    public JsonNode parameters(DifyConfig config) {
        HttpRequest request = baseRequest(config, config.apiRoot() + "/parameters")
                .GET()
                .build();
        HttpResponse<String> response = send(config, request);
        return parse(response.body());
    }

    private JsonNode post(DifyConfig config, String path, Object body) {
        String payload;
        try {
            payload = objectMapper.writeValueAsString(body);
        } catch (IOException e) {
            throw new DifyClientException("运行入参序列化失败：" + e.getMessage(), e);
        }
        HttpRequest request = baseRequest(config, config.apiRoot() + path)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = send(config, request);
        return parse(response.body());
    }

    private HttpRequest.Builder baseRequest(DifyConfig config, String url) {
        return HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(config.timeoutSeconds()))
                .header("Authorization", "Bearer " + config.apiKey())
                .header("Accept", "application/json");
    }

    private HttpResponse<String> send(DifyConfig config, HttpRequest request) {
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int status = response.statusCode();
            if (status < 200 || status >= 300) {
                String snippet = snippet(response.body());
                log.warn("Dify 调用失败 {} {}：{}", status, request.uri().getPath(), snippet);
                if (status == 401 || status == 403) {
                    throw new DifyClientException("Dify 拒绝访问（" + status + "），请检查应用密钥是否有效：" + snippet, status, null);
                }
                if (status == 404) {
                    throw new DifyClientException("Dify 接口不存在（404），请检查 API 地址与应用ID：" + snippet, status, null);
                }
                throw new DifyClientException("Dify 返回错误（" + status + "）：" + snippet, status, null);
            }
            return response;
        } catch (HttpTimeoutException e) {
            throw new DifyClientException("Dify 调用超时（" + config.timeoutSeconds() + " 秒），可在参数配置调整 dify.timeout.seconds", e);
        } catch (IOException e) {
            throw new DifyClientException("Dify 服务不可达：" + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DifyClientException("Dify 调用被中断", e);
        }
    }

    private JsonNode parse(String body) {
        if (body == null || body.isBlank()) {
            throw new DifyClientException("Dify 返回空响应");
        }
        try {
            return objectMapper.readTree(body);
        } catch (IOException e) {
            throw new DifyClientException("Dify 响应不是合法 JSON：" + snippet(body), e);
        }
    }

    private static String snippet(String body) {
        if (body == null || body.isBlank()) {
            return "";
        }
        String text = body.trim();
        return text.length() <= BODY_SNIPPET_LIMIT ? text : text.substring(0, BODY_SNIPPET_LIMIT) + "…";
    }
}
