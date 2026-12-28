package cn.com.css.config;

import org.apache.catalina.connector.Connector;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 放行路径中的编码斜杠 {@code %2F}。
 *
 * <p>Dify 控制台会把供应商标识 {@code langgenius/ollama/ollama} 编码为
 * {@code langgenius%2Follama%2Follama} 放在路径中请求模型参数规则。Tomcat 默认拒绝
 * encoded solidus 并在进入 Spring MVC 前直接返回裸 HTML 400，导致嵌入页选择模型时报 HTTP 400。
 * 这里保持编码原样透传给 {@code /dify} 代理和上游 Dify，不做路径解码或本地资源映射。
 */
@Configuration
public class EncodedSolidusTomcatConfig {

    @Bean
    public WebServerFactoryCustomizer<TomcatServletWebServerFactory> encodedSolidusCustomizer() {
        return factory -> factory.addConnectorCustomizers(EncodedSolidusTomcatConfig::configureConnector);
    }

    static void configureConnector(Connector connector) {
        connector.setEncodedSolidusHandling("passthrough");
    }
}
