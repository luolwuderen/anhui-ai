package cn.com.css.biz.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 模型配额与预算口径（《厂商算力需求填报表 V4.1》）：
 * 日 2.77 亿、月 5.54 亿 token，单项目约 65.99 万 token，10 路并发，TPM 21 万 / RPM 22。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.ai.quota")
public class AiQuotaProperties {

    /** 日配额（token），0 表示不限 */
    private long dailyTokens = 277_000_000L;

    /** 月配额（token），0 表示不限 */
    private long monthlyTokens = 554_000_000L;

    /** 单项目预计消耗（token），用于反推可承载项目数 */
    private long perProjectTokens = 659_900L;

    private int maxConcurrency = 10;

    private int tpm = 210_000;

    private int rpm = 22;

    /** 成本折算单价（元/百万 token），0 表示未配置 */
    private double costPerMillionTokens = 0.0;

    /** 用量超过该比例后开始自动降速 */
    private double throttleThreshold = 0.8;

    /** 429 冷却时长（秒），未返回 Retry-After 时使用 */
    private int cooldownSeconds = 10;

    /** 配额守卫开关：关闭后不做配额拦截与降速 */
    private boolean guardEnabled = true;
}
