package cn.com.css.biz.integration;

import cn.com.css.biz.entity.SysIntegration;
import cn.com.css.biz.mapper.SysIntegrationMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 对接配置解析：数据库配置优先，缺失项回落 yml；密钥解密后仅在内存中使用。
 * 读取结果缓存 5 秒，配置保存与切换后主动失效。
 */
@Component
public class IntegrationConfigProvider {

    private static final Logger log = LoggerFactory.getLogger(IntegrationConfigProvider.class);
    private static final long TTL_MS = 5_000L;

    private final SysIntegrationMapper integrationMapper;
    private final IntegrationProperties properties;
    private final IntegrationSecretCipher secretCipher;

    private volatile IntegrationConfig cached;
    private volatile long loadedAtMs;

    public IntegrationConfigProvider(SysIntegrationMapper integrationMapper,
                                     IntegrationProperties properties,
                                     IntegrationSecretCipher secretCipher) {
        this.integrationMapper = integrationMapper;
        this.properties = properties;
        this.secretCipher = secretCipher;
    }

    public IntegrationConfig current() {
        IntegrationConfig value = cached;
        if (value != null && System.currentTimeMillis() - loadedAtMs < TTL_MS) {
            return value;
        }
        synchronized (this) {
            if (cached != null && System.currentTimeMillis() - loadedAtMs < TTL_MS) {
                return cached;
            }
            IntegrationConfig fresh = build();
            cached = fresh;
            loadedAtMs = System.currentTimeMillis();
            return fresh;
        }
    }

    public void invalidate() {
        cached = null;
        loadedAtMs = 0L;
    }

    private IntegrationConfig build() {
        SysIntegration row = null;
        try {
            List<SysIntegration> rows = integrationMapper.selectList(new LambdaQueryWrapper<SysIntegration>()
                    .eq(SysIntegration::getCode, SysIntegration.CODE_DEBT));
            if (rows != null && !rows.isEmpty()) {
                row = rows.get(0);
            }
        } catch (RuntimeException e) {
            // 迁移未执行或表不可用时不影响启动，按未配置处理
            log.warn("读取对接配置失败，按未配置处理：{}", e.getMessage());
        }
        String baseUrl = firstNonBlank(row == null ? null : row.getBaseUrl(), properties.getBaseUrl());
        String authType = firstNonBlank(row == null ? null : row.getAuthType(), properties.getAuthType());
        String appKey = firstNonBlank(row == null ? null : row.getAppKey(), properties.getAppKey());
        String secret = firstNonBlank(row == null ? "" : secretCipher.decrypt(row.getAppSecretCipher()),
                properties.getAppSecret());
        int timeout = positive(row == null ? null : row.getTimeoutMs(), properties.getTimeoutMs());
        int batch = positive(row == null ? null : row.getBatchSize(), properties.getBatchSize());
        boolean enabled = row == null ? properties.isEnabled() : row.getEnabled() != null && row.getEnabled() == 1;
        return new IntegrationConfig(baseUrl, normalizeAuth(authType), appKey, secret, timeout, batch, enabled);
    }

    private String normalizeAuth(String authType) {
        if (authType == null || authType.isBlank()) {
            return IntegrationConfig.AUTH_HMAC;
        }
        String value = authType.trim().toUpperCase();
        return switch (value) {
            case IntegrationConfig.AUTH_BEARER, IntegrationConfig.AUTH_NONE -> value;
            default -> IntegrationConfig.AUTH_HMAC;
        };
    }

    private int positive(Integer value, int fallback) {
        return value != null && value > 0 ? value : fallback;
    }

    private String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank()) {
            return first.trim();
        }
        return second == null ? "" : second.trim();
    }
}
