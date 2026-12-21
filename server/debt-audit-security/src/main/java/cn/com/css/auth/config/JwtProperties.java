package cn.com.css.auth.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "app.jwt")
public class JwtProperties {

    private String secret = "debt-audit-ai-platform-jwt-secret-key-2026-change-me";
    private long expireMinutes = 120;
}
