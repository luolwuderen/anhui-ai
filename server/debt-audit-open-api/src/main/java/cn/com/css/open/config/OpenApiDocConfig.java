package cn.com.css.open.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 接口文档配置（T11-13）：springdoc 自动生成 OpenAPI 3 文档，按「平台管理 / 开放接口」分组。
 *
 * <p>文档地址：{@code /swagger-ui/index.html}（平台管理分组）与 {@code /swagger-ui/index.html?urls.primaryName=open-api}；
 * 原始 JSON：{@code /v3/api-docs}（全量）、{@code /v3/api-docs/open-api}、{@code /v3/api-docs/platform-api}。
 * 生产环境可通过 {@code springdoc.api-docs.enabled=false} 与 {@code springdoc.swagger-ui.enabled=false} 关闭。
 */
@Configuration
public class OpenApiDocConfig {

    @Bean
    public OpenAPI platformOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("专项债券项目 AI 智能审核平台接口")
                        .version("1.0.0")
                        .description("平台管理接口使用登录令牌（Authorization: Bearer <token>）；"
                                + "开放接口需先调用 /api/open/v1/auth/token 用 AppKey/AppSecret 换取 access_token。"))
                .components(new Components().addSecuritySchemes("openApiToken",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("开放接口访问令牌，由 /api/open/v1/auth/token 签发，默认有效期 30 分钟")));
    }

    @Bean
    public GroupedOpenApi openApiGroup() {
        return GroupedOpenApi.builder()
                .group("open-api")
                .displayName("开放接口（第三方）")
                .pathsToMatch("/api/open/**")
                .build();
    }

    @Bean
    public GroupedOpenApi platformApiGroup() {
        return GroupedOpenApi.builder()
                .group("platform-api")
                .displayName("平台管理接口")
                .pathsToExclude("/api/open/**")
                .build();
    }
}
