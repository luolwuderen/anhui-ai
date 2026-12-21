package cn.com.css.biz.ai.component;

import cn.com.css.biz.config.MilvusProperties;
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
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 向量索引客户端（Milvus 2.4+ RESTful API）：把知识库片段向量写入独立向量库并做 ANN 召回，
 * 替代库表全量加载 + 进程内余弦的演示级实现。
 * 未配置地址/集合或调用异常时 {@link #replaceDoc} 返回 false、{@link #search} 返回 null，
 * 由调用方回落原有库表余弦与关键词打分，不伪造召回结果。
 */
@Component
public class VectorIndexClient {

    private static final Logger log = LoggerFactory.getLogger(VectorIndexClient.class);

    /** 主键字段：沿用库表片段 ID，召回后可直接回表取正文 */
    static final String PK_FIELD = "chunk_id";
    static final String VECTOR_FIELD = "vector";
    static final String METRIC = "COSINE";

    private final MilvusProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient client;

    /** 集合已就绪的配置指纹，配置变化或调用失败后置空以便下次重建 */
    private volatile String readyKey;

    public VectorIndexClient(MilvusProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getTimeoutMs()))
                .build();
    }

    public boolean isConfigured() {
        return properties.isConfigured();
    }

    public String collection() {
        return properties.getCollection();
    }

    public int dimension() {
        return properties.getDimension();
    }

    /**
     * 覆盖写入单个文档的全部片段向量：先按 doc_id 清理旧向量再批量写入，保证重建索引幂等。
     * 片段列表为空时等价于清理该文档历史向量。
     */
    public boolean replaceDoc(Long docId, Long libId, List<Point> points) {
        if (!isConfigured() || docId == null) {
            return false;
        }
        if (points == null || points.isEmpty()) {
            return deleteDoc(docId);
        }
        try {
            ensureCollection();
            deleteByFilter("doc_id in [" + docId + "]");
            List<Map<String, Object>> rows = new ArrayList<>(points.size());
            for (Point point : points) {
                List<Double> vector = point.vector();
                if (vector == null || vector.size() != dimension()) {
                    throw new IllegalStateException("片段向量维度与配置维度 " + dimension() + " 不一致");
                }
                Map<String, Object> row = new LinkedHashMap<>();
                row.put(PK_FIELD, point.chunkId());
                row.put("doc_id", docId);
                row.put("lib_id", libId == null ? 0L : libId);
                row.put(VECTOR_FIELD, vector);
                rows.add(row);
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("collectionName", collection());
            body.put("data", rows);
            call("/v2/vectordb/entities/insert", body);
            return true;
        } catch (RuntimeException e) {
            readyKey = null;
            log.warn("向量库写入失败（文档 {}），检索回落库表余弦：{}", docId, e.getMessage());
            return false;
        }
    }

    /** 清理单个文档的向量；未配置或失败仅记录，不影响库表数据 */
    public boolean deleteDoc(Long docId) {
        if (!isConfigured() || docId == null) {
            return false;
        }
        try {
            deleteByFilter("doc_id in [" + docId + "]");
            return true;
        } catch (RuntimeException e) {
            readyKey = null;
            log.warn("向量库清理失败（文档 {}）：{}", docId, e.getMessage());
            return false;
        }
    }

    /**
     * 向量召回：返回命中片段 ID 与余弦相似度，按相似度降序；未配置、维度不符或调用异常返回 null。
     */
    public List<Hit> search(List<Long> libIds, List<Double> vector, int limit) {
        if (!isConfigured() || vector == null || vector.isEmpty()
                || libIds == null || libIds.isEmpty()) {
            return null;
        }
        if (vector.size() != dimension()) {
            log.warn("查询向量维度 {} 与向量库配置维度 {} 不一致，跳过向量召回", vector.size(), dimension());
            return null;
        }
        try {
            ensureCollection();
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("collectionName", collection());
            body.put("data", List.of(vector));
            body.put("annsField", VECTOR_FIELD);
            body.put("limit", Math.max(1, limit));
            body.put("outputFields", List.of("doc_id", "lib_id"));
            body.put("filter", "lib_id in " + libIds);
            body.put("searchParams", Map.of("metricType", METRIC));
            JsonNode root = call("/v2/vectordb/entities/search", body);
            return parseHits(root);
        } catch (RuntimeException e) {
            readyKey = null;
            log.warn("向量库召回失败，回落库表余弦：{}", e.getMessage());
            return null;
        }
    }

    /** 解析召回响应：兼容主键在 id / chunk_id / entity 三种返回位置。 */
    public List<Hit> parseHits(JsonNode root) {
        JsonNode data = root.path("data");
        if (!data.isArray()) {
            return List.of();
        }
        List<Hit> hits = new ArrayList<>();
        for (JsonNode item : data) {
            JsonNode id = item.path("id");
            if (id.isMissingNode() || id.isNull()) {
                id = item.path(PK_FIELD);
            }
            if (id.isMissingNode() || id.isNull()) {
                id = item.path("entity").path(PK_FIELD);
            }
            if (!id.canConvertToLong()) {
                continue;
            }
            double score = item.path("distance").asDouble(0);
            hits.add(new Hit(id.asLong(), Math.max(0, Math.min(1, score))));
        }
        return hits;
    }

    /** 集合不存在时按配置维度创建（动态字段承载 doc_id / lib_id，便于按库过滤）。 */
    private void ensureCollection() {
        String key = properties.getBaseUrl().trim() + "|" + collection() + "|" + dimension();
        if (key.equals(readyKey)) {
            return;
        }
        synchronized (this) {
            if (key.equals(readyKey)) {
                return;
            }
            JsonNode has = call("/v2/vectordb/collections/has",
                    Map.of("collectionName", collection()));
            if (!has.path("data").path("has").asBoolean(false)) {
                Map<String, Object> create = new LinkedHashMap<>();
                create.put("collectionName", collection());
                create.put("dimension", dimension());
                create.put("metricType", METRIC);
                create.put("primaryFieldName", PK_FIELD);
                create.put("vectorFieldName", VECTOR_FIELD);
                create.put("idType", "Int64");
                create.put("autoID", false);
                create.put("enableDynamicField", true);
                call("/v2/vectordb/collections/create", create);
                log.info("向量库集合 {} 已创建，维度 {}，度量 {}", collection(), dimension(), METRIC);
            }
            readyKey = key;
        }
    }

    private void deleteByFilter(String filter) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("collectionName", collection());
        body.put("filter", filter);
        call("/v2/vectordb/entities/delete", body);
    }

    private JsonNode call(String path, Map<String, Object> body) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(endpoint(path)))
                .timeout(Duration.ofMillis(properties.getTimeoutMs()))
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(write(body), StandardCharsets.UTF_8));
        if (properties.getApiKey() != null && !properties.getApiKey().isBlank()) {
            builder.header("Authorization", "Bearer " + properties.getApiKey().trim());
        }
        HttpResponse<String> response;
        try {
            response = client.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("向量库调用被中断", e);
        } catch (IOException e) {
            throw new IllegalStateException("向量库调用失败：" + e.getMessage(), e);
        }
        if (response.statusCode() != 200) {
            throw new IllegalStateException("向量库返回 HTTP " + response.statusCode());
        }
        JsonNode root = read(response.body());
        int code = root.path("code").asInt(-1);
        if (code != 0) {
            throw new IllegalStateException("向量库返回错误码 " + code + "：" + root.path("message").asText(""));
        }
        return root;
    }

    private String endpoint(String path) {
        String base = properties.getBaseUrl().trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + path;
    }

    private String write(Map<String, Object> body) {
        try {
            return objectMapper.writeValueAsString(body);
        } catch (IOException e) {
            throw new IllegalStateException("向量库请求序列化失败", e);
        }
    }

    private JsonNode read(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (IOException e) {
            throw new IllegalStateException("向量库响应不是合法 JSON", e);
        }
    }

    /** 待写入片段：库表片段 ID + 向量 */
    public record Point(long chunkId, List<Double> vector) {
    }

    /** 召回命中：片段 ID + 余弦相似度（0~1） */
    public record Hit(long chunkId, double score) {
    }
}
