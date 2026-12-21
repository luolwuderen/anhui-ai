package cn.com.css.biz.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AiServiceProbeTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AiServiceProbe probe = new AiServiceProbe(objectMapper);

    @Test
    @DisplayName("数组下标字段可正确定位向量值")
    void shouldLocateArrayIndex() throws Exception {
        JsonNode node = objectMapper.readTree("{\"data\":[{\"embedding\":[0.1,0.2]}]}");

        JsonNode located = probe.locate(node, "data/0/embedding");

        assertThat(located.isArray()).isTrue();
        assertThat(located).hasSize(2);
    }

    @Test
    @DisplayName("对象字段缺失时返回缺失节点而不是抛异常")
    void shouldReturnMissingNode() throws Exception {
        JsonNode node = objectMapper.readTree("{\"data\":[]}");

        assertThat(probe.locate(node, "data/0/embedding").isMissingNode()).isTrue();
    }
}
