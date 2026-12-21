package cn.com.css.biz.service.impl;

import cn.com.css.biz.ai.AiConfidenceService;
import cn.com.css.biz.config.AiSimilarityProperties;
import cn.com.css.biz.dto.TextSimilarityRequest;
import cn.com.css.biz.dto.TextSimilarityVO;
import cn.com.css.biz.service.TextSimilarityService;
import cn.com.css.common.exception.BizException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link TextSimilarityService} 的默认实现。
 */
@Service
public class TextSimilarityServiceImpl implements TextSimilarityService {

    private static final Logger log = LoggerFactory.getLogger(TextSimilarityService.class);

    private final AiSimilarityProperties properties;
    private final AiConfidenceService confidenceService;
    private final ObjectMapper objectMapper;
    private final HttpClient client;

    public TextSimilarityServiceImpl(AiSimilarityProperties properties, AiConfidenceService confidenceService,
                                 ObjectMapper objectMapper) {
        this.properties = properties;
        this.confidenceService = confidenceService;
        this.objectMapper = objectMapper;
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getTimeoutMs()))
                .build();
    }

    @Override
    public TextSimilarityVO compare(TextSimilarityRequest request) {
        String left = normalize(request == null ? null : request.getLeftText());
        String right = normalize(request == null ? null : request.getRightText());
        if (left.isEmpty() || right.isEmpty()) {
            throw new BizException("请提供待比对的两段文本");
        }
        BigDecimal threshold = clamp(request.getThreshold() == null
                ? confidenceService.threshold(AiConfidenceService.SCENE_SIMILARITY) : request.getThreshold());

        TextSimilarityVO vo = new TextSimilarityVO();
        vo.setThreshold(threshold);
        vo.setLeftLength(left.length());
        vo.setRightLength(right.length());
        vo.setEditScore(editSimilarity(left, right));

        BigDecimal semantic = null;
        if (properties.isConfigured()) {
            try {
                semantic = semanticSimilarity(left, right);
            } catch (RuntimeException e) {
                log.warn("语义相似度调用失败，回落编辑距离：{}", e.getMessage());
                vo.setDegraded(true);
                vo.setNotice("语义模型不可用，已回落编辑距离：" + e.getMessage());
            }
        } else {
            vo.setNotice("未接入语义向量服务（app.ai.similarity.base-url 为空），按编辑距离比对");
        }
        vo.setSemanticScore(semantic);
        BigDecimal score = semantic == null ? vo.getEditScore() : semantic.max(vo.getEditScore());
        vo.setScore(score);
        vo.setMatched(score.compareTo(threshold) >= 0);
        vo.setMethod(semantic == null ? "EDIT" : "SEMANTIC");
        return vo;
    }

    @Override
    public BigDecimal editSimilarity(String left, String right) {
        int distance = levenshtein(left, right);
        int max = Math.max(left.length(), right.length());
        double score = max == 0 ? 1.0 : 1.0 - (double) distance / max;
        return BigDecimal.valueOf(score).setScale(4, RoundingMode.HALF_UP);
    }

    private BigDecimal semanticSimilarity(String left, String right) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", properties.getModel());
        body.put("input", List.of(left, right));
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
            throw new IllegalStateException("语义向量调用被中断", e);
        } catch (IOException e) {
            throw new IllegalStateException("语义向量调用失败：" + e.getMessage(), e);
        }
        if (response.statusCode() != 200) {
            throw new IllegalStateException("语义向量服务返回 HTTP " + response.statusCode());
        }
        JsonNode data = read(response.body()).path("data");
        if (!data.isArray() || data.size() < 2
                || !data.get(0).path("embedding").isArray() || !data.get(1).path("embedding").isArray()) {
            throw new IllegalStateException("语义向量服务返回格式不正确");
        }
        double cosine = cosine(data.get(0).path("embedding"), data.get(1).path("embedding"));
        return BigDecimal.valueOf(Math.max(0, Math.min(1, cosine))).setScale(4, RoundingMode.HALF_UP);
    }

    private double cosine(JsonNode left, JsonNode right) {
        int size = Math.min(left.size(), right.size());
        double dot = 0;
        double leftNorm = 0;
        double rightNorm = 0;
        for (int i = 0; i < size; i++) {
            double a = left.get(i).asDouble();
            double b = right.get(i).asDouble();
            dot += a * b;
            leftNorm += a * a;
            rightNorm += b * b;
        }
        if (leftNorm == 0 || rightNorm == 0) {
            return 0;
        }
        return dot / (Math.sqrt(leftNorm) * Math.sqrt(rightNorm));
    }

    private int levenshtein(String left, String right) {
        int[] previous = new int[right.length() + 1];
        int[] current = new int[right.length() + 1];
        for (int j = 0; j <= right.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= left.length(); i++) {
            current[0] = i;
            char leftChar = left.charAt(i - 1);
            for (int j = 1; j <= right.length(); j++) {
                int cost = leftChar == right.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[right.length()];
    }

    private String normalize(String text) {
        if (text == null) {
            return "";
        }
        String compact = text.replaceAll("\\s+", "");
        return compact.length() > properties.getMaxLength()
                ? compact.substring(0, properties.getMaxLength()) : compact;
    }

    private String endpoint() {
        String base = properties.getBaseUrl().trim();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/embeddings";
    }

    private String write(Map<String, Object> body) {
        try {
            return objectMapper.writeValueAsString(body);
        } catch (IOException e) {
            throw new IllegalStateException("相似度请求序列化失败", e);
        }
    }

    private JsonNode read(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (IOException e) {
            throw new IllegalStateException("语义向量响应不是合法 JSON", e);
        }
    }

    private BigDecimal clamp(double value) {
        double bounded = Math.max(0, Math.min(1, value));
        return BigDecimal.valueOf(bounded).setScale(4, RoundingMode.HALF_UP);
    }
}
