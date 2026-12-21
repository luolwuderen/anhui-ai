package cn.com.css.biz.ai;

import cn.com.css.biz.ai.component.VectorIndexClient;
import cn.com.css.biz.config.MilvusProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class VectorIndexClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private VectorIndexClient configured() {
        MilvusProperties properties = new MilvusProperties();
        properties.setBaseUrl("http://127.0.0.1:19530");
        properties.setCollection("debt_audit_kb");
        properties.setDimension(2);
        return new VectorIndexClient(properties, objectMapper);
    }

    @Test
    @DisplayName("未配置向量库时不写入也不召回，由调用方回落")
    void shouldSkipWhenNotConfigured() {
        VectorIndexClient client = new VectorIndexClient(new MilvusProperties(), objectMapper);

        assertThat(client.isConfigured()).isFalse();
        assertThat(client.replaceDoc(1L, 2L,
                List.of(new VectorIndexClient.Point(3L, List.of(1.0, 0.0))))).isFalse();
        assertThat(client.deleteDoc(1L)).isFalse();
        assertThat(client.search(List.of(1L), List.of(1.0, 0.0), 5)).isNull();
    }

    @Test
    @DisplayName("查询向量维度与配置不一致时跳过召回，不发起错误请求")
    void shouldSkipWhenDimensionMismatch() {
        VectorIndexClient client = configured();

        assertThat(client.search(List.of(1L), List.of(1.0, 0.0, 0.0), 5)).isNull();
    }

    @Test
    @DisplayName("召回响应兼容主键返回位置，相似度截断到 0~1，缺主键条目丢弃")
    void shouldParseHits() throws Exception {
        VectorIndexClient client = configured();
        String json = "{\"code\":0,\"data\":["
                + "{\"id\":11,\"distance\":0.93},"
                + "{\"chunk_id\":12,\"distance\":1.2},"
                + "{\"id\":13,\"distance\":-0.2},"
                + "{\"distance\":0.5}]}";

        List<VectorIndexClient.Hit> hits = client.parseHits(objectMapper.readTree(json));

        assertThat(hits).containsExactly(
                new VectorIndexClient.Hit(11L, 0.93),
                new VectorIndexClient.Hit(12L, 1.0),
                new VectorIndexClient.Hit(13L, 0.0));
    }
}
