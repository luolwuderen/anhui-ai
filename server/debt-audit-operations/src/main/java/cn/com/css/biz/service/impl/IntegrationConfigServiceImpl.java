package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.IntegrationConfigSaveRequest;
import cn.com.css.biz.dto.IntegrationConfigVO;
import cn.com.css.biz.dto.IntegrationTestVO;
import cn.com.css.biz.entity.SysIntegration;
import cn.com.css.biz.integration.IntegratedDebtClient;
import cn.com.css.biz.integration.IntegrationConfig;
import cn.com.css.biz.integration.IntegrationConfigProvider;
import cn.com.css.biz.integration.IntegrationException;
import cn.com.css.biz.integration.IntegrationPage;
import cn.com.css.biz.integration.IntegrationSecretCipher;
import cn.com.css.biz.mapper.SysIntegrationMapper;
import cn.com.css.biz.service.IntegrationConfigService;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * {@link IntegrationConfigService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class IntegrationConfigServiceImpl implements IntegrationConfigService {

    private static final Set<String> AUTH_TYPES = Set.of(
            IntegrationConfig.AUTH_HMAC, IntegrationConfig.AUTH_BEARER, IntegrationConfig.AUTH_NONE);

    private final SysIntegrationMapper integrationMapper;
    private final IntegrationConfigProvider configProvider;
    private final IntegrationSecretCipher secretCipher;
    private final IntegratedDebtClient client;

    @Override
    public IntegrationConfigVO overview() {
        IntegrationConfig config = configProvider.current();
        SysIntegration row = findRow();
        IntegrationConfigVO vo = new IntegrationConfigVO();
        vo.setBaseUrl(config.baseUrl());
        vo.setAuthType(config.authType());
        vo.setAppKey(config.appKey());
        boolean configured = config.appSecret() != null && !config.appSecret().isBlank();
        vo.setAppSecretConfigured(configured);
        vo.setAppSecretMasked(configured ? secretCipher.mask(config.appSecret()) : "");
        vo.setTimeoutMs(config.timeoutMs());
        vo.setBatchSize(config.batchSize());
        vo.setEnabled(config.enabled());
        vo.setRemark(row == null || row.getRemark() == null ? "" : row.getRemark());
        return vo;
    }

    @Transactional
    @Override
    public IntegrationConfigVO save(IntegrationConfigSaveRequest request) {
        String authType = normalizeAuth(request.getAuthType());
        String baseUrl = request.getBaseUrl() == null ? null : request.getBaseUrl().trim();
        if (baseUrl != null && !baseUrl.isEmpty() && !baseUrl.startsWith("http://") && !baseUrl.startsWith("https://")) {
            throw new BizException("接入地址必须以 http:// 或 https:// 开头");
        }
        int timeoutMs = clamp(request.getTimeoutMs(), 1000, 120_000, 10_000);
        int batchSize = clamp(request.getBatchSize(), 1, 500, 50);

        SysIntegration row = findRow();
        boolean insert = row == null;
        if (insert) {
            row = new SysIntegration();
            row.setCode(SysIntegration.CODE_DEBT);
            row.setBaseUrl("");
            row.setAppKey("");
            row.setAppSecretCipher("");
            row.setRemark("");
        }
        if (baseUrl != null) {
            row.setBaseUrl(baseUrl);
        }
        row.setAuthType(authType);
        if (request.getAppKey() != null) {
            row.setAppKey(request.getAppKey().trim());
        }
        row.setTimeoutMs(timeoutMs);
        row.setBatchSize(batchSize);
        if (request.getEnabled() != null) {
            row.setEnabled(request.getEnabled() ? 1 : 0);
        } else if (insert) {
            row.setEnabled(0);
        }
        if (request.getRemark() != null) {
            row.setRemark(request.getRemark().trim());
        }
        // 密钥留空表示保持原值，填写则加密覆盖
        if (request.getAppSecret() != null && !request.getAppSecret().isBlank()) {
            row.setAppSecretCipher(secretCipher.encrypt(request.getAppSecret()));
        }
        row.setUpdateTime(LocalDateTime.now());
        if (insert) {
            integrationMapper.insert(row);
        } else {
            integrationMapper.updateById(row);
        }
        configProvider.invalidate();
        return overview();
    }

    @Override
    public IntegrationTestVO test() {
        IntegrationConfig config = configProvider.current();
        if (!config.usable()) {
            return new IntegrationTestVO(false, 0L, "未启用对接或缺少接入地址 / 密钥，请先保存配置", "");
        }
        long start = System.currentTimeMillis();
        try {
            IntegrationPage page = client.fetchPendingProjects(null, 1, 1);
            return new IntegrationTestVO(true, System.currentTimeMillis() - start,
                    "连通正常，上游返回 " + page.total() + " 条待评审项目", "");
        } catch (IntegrationException e) {
            return new IntegrationTestVO(false, System.currentTimeMillis() - start, e.getMessage(), e.requestId());
        }
    }

    private SysIntegration findRow() {
        List<SysIntegration> rows = integrationMapper.selectList(new LambdaQueryWrapper<SysIntegration>()
                .eq(SysIntegration::getCode, SysIntegration.CODE_DEBT));
        return rows == null || rows.isEmpty() ? null : rows.get(0);
    }

    private String normalizeAuth(String authType) {
        if (authType == null || authType.isBlank()) {
            return IntegrationConfig.AUTH_HMAC;
        }
        String value = authType.trim().toUpperCase();
        if (!AUTH_TYPES.contains(value)) {
            throw new BizException("不支持的鉴权方式：" + authType);
        }
        return value;
    }

    private int clamp(Integer value, int min, int max, int fallback) {
        if (value == null) {
            return fallback;
        }
        return Math.max(min, Math.min(max, value));
    }
}
