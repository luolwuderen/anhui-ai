package cn.com.css.biz.integration;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 一体化债务系统对接参数：数据库 sys_integration 优先，此处仅作环境变量注入与兜底。
 * base-url 为空表示未接入，抽取与回传按未配置处理并给出明确提示。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.integration.debt")
public class IntegrationProperties {

    private String baseUrl = "";
    private String authType = "HMAC";
    private String appKey = "";
    private String appSecret = "";
    private int timeoutMs = 10_000;
    private int batchSize = 50;
    private boolean enabled = false;
    /** 是否启用定时抽取，默认关闭，避免未联调时自动外呼 */
    private boolean scheduleEnabled = false;
    private String pullCron = "0 0/30 * * * ?";
}
