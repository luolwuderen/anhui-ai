package cn.com.css.biz.service.impl;

import cn.com.css.biz.ai.AiChatResult;
import cn.com.css.biz.ai.enums.AiChatScene;
import cn.com.css.biz.ai.AiKeyCipher;
import cn.com.css.biz.ai.AiModelCandidate;
import cn.com.css.biz.ai.exception.AiModelException;
import cn.com.css.biz.ai.AiModelGateway;
import cn.com.css.biz.ai.enums.AiProviderCode;
import cn.com.css.biz.ai.AiProviderResolver;
import cn.com.css.biz.ai.AiProviderSettings;
import cn.com.css.biz.dto.AiProviderOverviewVO;
import cn.com.css.biz.dto.AiProviderSaveRequest;
import cn.com.css.biz.dto.AiProviderTestVO;
import cn.com.css.biz.dto.AiProviderVO;
import cn.com.css.biz.dto.AiSceneRouteVO;
import cn.com.css.biz.entity.SysAiProvider;
import cn.com.css.biz.entity.SysAiSceneRoute;
import cn.com.css.biz.mapper.SysAiProviderMapper;
import cn.com.css.biz.mapper.SysAiSceneRouteMapper;
import cn.com.css.biz.service.AiProviderService;
import cn.com.css.common.exception.BizException;
import cn.com.css.common.tenant.TenantContext;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * {@link AiProviderService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class AiProviderServiceImpl implements AiProviderService {

    private static final String PROBE_SYSTEM = "你是连通性探测助手，收到用户消息后只回复 OK。";
    private static final String PROBE_USER = "ping";

    private final SysAiProviderMapper providerMapper;
    private final SysAiSceneRouteMapper routeMapper;
    private final SysParamMapper paramMapper;
    private final AiProviderResolver resolver;
    private final AiKeyCipher keyCipher;
    private final AiModelGateway modelGateway;

    @Override
    public AiProviderOverviewVO overview() {
        AiProviderResolver.Snapshot snapshot = resolver.snapshot();
        AiProviderOverviewVO overview = new AiProviderOverviewVO();
        overview.setActive(snapshot.active());
        overview.setFallbackConfigured(snapshot.fallbackConfigured());
        List<AiProviderVO> providers = new ArrayList<>();
        for (AiProviderSettings settings : snapshot.providers().values()) {
            providers.add(toVO(settings));
        }
        overview.setProviders(providers);
        List<AiSceneRouteVO> scenes = new ArrayList<>();
        for (AiChatScene scene : AiChatScene.values()) {
            String key = scene.name().toLowerCase();
            scenes.add(new AiSceneRouteVO(key, snapshot.sceneRoutes().getOrDefault(key, "")));
        }
        overview.setScenes(scenes);
        return overview;
    }

    @Transactional
    @Override
    public AiProviderVO save(String code, AiProviderSaveRequest request) {
        AiProviderCode provider = requireProvider(code);
        List<SysAiProvider> rows = providerMapper.selectList(new LambdaQueryWrapper<SysAiProvider>()
                .eq(SysAiProvider::getProviderCode, provider.code()));
        SysAiProvider row = rows.isEmpty() ? new SysAiProvider() : rows.get(0);
        boolean insert = row.getId() == null;
        row.setProviderCode(provider.code());
        row.setProviderName(provider.label());
        if (request.getBaseUrl() != null) {
            row.setBaseUrl(request.getBaseUrl().trim());
        } else if (insert) {
            row.setBaseUrl("");
        }
        if (request.getFastModel() != null) {
            row.setFastModel(request.getFastModel().trim());
        } else if (insert) {
            row.setFastModel("");
        }
        if (request.getMainModel() != null) {
            row.setMainModel(request.getMainModel().trim());
        } else if (insert) {
            row.setMainModel("");
        }
        if (request.getReviewModel() != null) {
            row.setReviewModel(request.getReviewModel().trim());
        } else if (insert) {
            row.setReviewModel("");
        }
        if (request.getEnabled() != null) {
            row.setEnabled(request.getEnabled() ? 1 : 0);
        } else if (insert) {
            row.setEnabled(1);
        }
        // 留空表示保持原密钥；填写新值则加密覆盖，空串无法清除密钥（避免误操作导致通道不可用）
        if (request.getApiKey() != null && !request.getApiKey().isBlank()) {
            row.setApiKeyCipher(keyCipher.encrypt(request.getApiKey()));
        } else if (insert) {
            row.setApiKeyCipher("");
        }
        row.setUpdateTime(LocalDateTime.now());
        if (insert) {
            providerMapper.insert(row);
        } else {
            providerMapper.updateById(row);
        }
        resolver.invalidate();
        AiProviderSettings settings = resolver.provider(provider.code());
        return settings == null ? toVO(row) : toVO(settings);
    }

    @Transactional
    @Override
    public void switchActive(String code) {
        AiProviderCode provider = requireProvider(code);
        // 参数键定向更新：selectParams 只返回键值，不带主键，不能用 updateById
        int rows = TenantContext.runAs(TenantContext.DEFAULT_TENANT_ID,
                () -> paramMapper.update(null, new UpdateWrapper<SysParam>()
                        .eq("param_key", AiProviderResolver.ACTIVE_KEY)
                        .set("param_value", provider.code())
                        .set("update_time", LocalDateTime.now())));
        if (rows == 0) {
            throw new BizException("模型供应商参数缺失，请先执行数据库迁移");
        }
        resolver.invalidate();
    }

    @Transactional
    @Override
    public void saveScenes(List<AiSceneRouteVO> routes) {
        if (routes == null) {
            return;
        }
        for (AiSceneRouteVO item : routes) {
            AiChatScene scene = parseScene(item.getScene());
            String providerCode = "";
            if (item.getProviderCode() != null && !item.getProviderCode().isBlank()) {
                providerCode = requireProvider(item.getProviderCode()).code();
            }
            List<SysAiSceneRoute> rows = routeMapper.selectList(new LambdaQueryWrapper<SysAiSceneRoute>()
                    .eq(SysAiSceneRoute::getScene, scene.name().toLowerCase()));
            SysAiSceneRoute row = rows.isEmpty() ? new SysAiSceneRoute() : rows.get(0);
            boolean insert = row.getId() == null;
            row.setScene(scene.name().toLowerCase());
            row.setProviderCode(providerCode);
            row.setUpdateTime(LocalDateTime.now());
            if (insert) {
                routeMapper.insert(row);
            } else {
                routeMapper.updateById(row);
            }
        }
        resolver.invalidate();
    }

    @Override
    public AiProviderTestVO test(String code) {
        AiProviderCode provider = requireProvider(code);
        AiProviderSettings settings = resolver.provider(provider.code());
        if (settings == null || !settings.usable()) {
            return new AiProviderTestVO(provider.code(), "", false, 0L, "未配置接入地址或 API Key，请先保存配置");
        }
        String model = settings.fastModel() != null && !settings.fastModel().isBlank()
                ? settings.fastModel() : settings.mainModel();
        if (model == null || model.isBlank()) {
            return new AiProviderTestVO(provider.code(), "", false, 0L, "未配置快通道模型名");
        }
        AiModelCandidate candidate = new AiModelCandidate(settings.code(), settings.baseUrl(), settings.apiKey(), model);
        try {
            AiChatResult result = modelGateway.probe(candidate, PROBE_SYSTEM, PROBE_USER);
            return new AiProviderTestVO(provider.code(), model, true, result.latencyMs(), "连通正常");
        } catch (AiModelException e) {
            return new AiProviderTestVO(provider.code(), model, false, 0L, e.getMessage());
        }
    }

    private AiProviderVO toVO(AiProviderSettings settings) {
        AiProviderVO vo = new AiProviderVO();
        vo.setCode(settings.code());
        vo.setName(settings.name());
        vo.setBaseUrl(settings.baseUrl());
        boolean configured = settings.apiKey() != null && !settings.apiKey().isBlank();
        vo.setApiKeyConfigured(configured);
        vo.setApiKeyMasked(configured ? keyCipher.mask(settings.apiKey()) : "");
        vo.setFastModel(settings.fastModel());
        vo.setMainModel(settings.mainModel());
        vo.setReviewModel(settings.reviewModel());
        vo.setEnabled(settings.enabled());
        vo.setUsable(settings.usable());
        return vo;
    }

    private AiProviderVO toVO(SysAiProvider row) {
        AiProviderVO vo = new AiProviderVO();
        vo.setCode(row.getProviderCode());
        vo.setName(row.getProviderName());
        vo.setBaseUrl(row.getBaseUrl());
        String plain = keyCipher.decrypt(row.getApiKeyCipher());
        boolean configured = plain != null && !plain.isBlank();
        vo.setApiKeyConfigured(configured);
        vo.setApiKeyMasked(configured ? keyCipher.mask(plain) : "");
        vo.setFastModel(row.getFastModel());
        vo.setMainModel(row.getMainModel());
        vo.setReviewModel(row.getReviewModel());
        vo.setEnabled(row.getEnabled() == null || row.getEnabled() == 1);
        vo.setUsable(vo.isEnabled() && row.getBaseUrl() != null && !row.getBaseUrl().isBlank() && configured);
        return vo;
    }

    private AiProviderCode requireProvider(String code) {
        AiProviderCode provider = AiProviderCode.of(code);
        if (provider == null) {
            throw new BizException("不支持的模型供应商：" + code);
        }
        return provider;
    }

    private AiChatScene parseScene(String scene) {
        if (scene == null || scene.isBlank()) {
            throw new BizException("场景编码不能为空");
        }
        try {
            return AiChatScene.valueOf(scene.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BizException("不支持的模型场景：" + scene);
        }
    }
}
