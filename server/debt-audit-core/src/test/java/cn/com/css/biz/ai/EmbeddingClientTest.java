package cn.com.css.biz.ai;

import cn.com.css.biz.ai.component.EmbeddingClient;
import cn.com.css.biz.config.AiSimilarityProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 向量化客户端契约测试：无需真实网络，覆盖响应解析与余弦计算。
 */
class EmbeddingClientTest {

    private final EmbeddingClient client = new EmbeddingClient(new AiSimilarityProperties(), new ObjectMapper());

    @Test
    void shouldParseEmbeddingsInOrder() {
        String json = "{\"data\":[{\"embedding\":[0.1,0.2]},{\"embedding\":[0.3,0.4]}]}";

        List<List<Double>> vectors = client.parseEmbeddings(json, 2);

        assertThat(vectors).hasSize(2);
        assertThat(vectors.get(1)).containsExactly(0.3, 0.4);
    }

    @Test
    void shouldRejectWhenEntriesMissing() {
        assertThatThrownBy(() -> client.parseEmbeddings("{\"data\":[{\"embedding\":[0.1]}]}", 2))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("条目数");
    }

    @Test
    void shouldRejectInvalidJson() {
        assertThatThrownBy(() -> client.parseEmbeddings("not json", 1))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("不是合法 JSON");
    }

    @Test
    void shouldComputeCosineInUnitRange() {
        assertThat(EmbeddingClient.cosine(List.of(1.0, 0.0), List.of(1.0, 0.0))).isEqualTo(1.0);
        assertThat(EmbeddingClient.cosine(List.of(1.0, 0.0), List.of(0.0, 1.0))).isZero();
        assertThat(EmbeddingClient.cosine(List.of(1.0, 0.0), List.of(-1.0, 0.0))).isZero();
        assertThat(EmbeddingClient.cosine(List.of(), List.of(1.0))).isZero();
    }

    @Test
    void shouldNotBeConfiguredByDefault() {
        assertThat(client.isConfigured()).isFalse();
    }
}
