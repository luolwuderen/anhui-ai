package cn.com.css.config;

import org.apache.catalina.connector.Connector;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EncodedSolidusTomcatConfigTest {

    @Test
    @DisplayName("Tomcat Connector 透传路径中的 %2F，供 Dify 供应商模型接口使用")
    void shouldPassThroughEncodedSolidus() {
        Connector connector = new Connector();

        EncodedSolidusTomcatConfig.configureConnector(connector);

        assertThat(connector.getEncodedSolidusHandling()).isEqualTo("passthrough");
    }
}
