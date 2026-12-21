package cn.com.css.biz.ai.impl;

import cn.com.css.biz.ai.enums.AiChatScene;
import cn.com.css.biz.ai.AiKeyCipher;
import cn.com.css.biz.ai.AiModelCandidate;
import cn.com.css.biz.ai.enums.AiProviderCode;
import cn.com.css.biz.ai.AiProviderResolver;
import cn.com.css.biz.ai.AiProviderSettings;
import cn.com.css.biz.config.AiModelProperties;
import cn.com.css.biz.entity.SysAiProvider;
import cn.com.css.biz.entity.SysAiSceneRoute;
import cn.com.css.biz.mapper.SysAiProviderMapper;
import cn.com.css.biz.mapper.SysAiSceneRouteMapper;
import cn.com.css.common.tenant.TenantContext;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link AiProviderResolver} 的默认实现。
 */
@Service
public class AiProviderResolverImpl implements AiProviderResolver {



    private static final long TTL_MS = 5_000L;

    private final SysAiProviderMapper providerMapper;
    private final SysAiSceneRouteMapper routeMapper;
    private final SysParamMapper paramMapper;
    private final AiModelProperties properties;
    private final AiKeyCipher keyCipher;

    private volatile Snapshot snapshot;
    private volatile long loadedAtMs;

    public AiProviderResolverImpl(SysAiProviderMapper providerMapper, SysAiSceneRouteMapper routeMapper,
                              SysParamMapper paramMapper, AiModelProperties properties, AiKeyCipher keyCipher) {
        this.providerMapper = providerMapper;
        this.routeMapper = routeMapper;
        this.paramMapper = paramMapper;
        this.properties = properties;
        this.keyCipher = keyCipher;
    }

    @Override
    public List<AiModelCandidate> candidates(AiChatScene scene) {
        Snapshot current = load();
        List<AiModelCandidate> out = new ArrayList<>();
        AiProviderSettings primary = pick(current, scene);
        if (primary != null) {
            append(out, primary, scene.modelKey());
        }
        for (AiProviderSettings settings : current.providers().values()) {
            if (primary != null && settings.code().equals(primary.code())) {
                continue;
            }
            if (settings.usable()) {
                append(out, settings, scene.modelKey());
            }
        }
        if (out.isEmpty()) {
            appendFallback(out, scene.modelKey());
        }
        return out;
    }

    @Override
    public boolean available() {
        return !candidates(AiChatScene.FRAGMENT).isEmpty();
    }

    @Override
    public Snapshot snapshot() {
        return load();
    }

    @Override
    public AiProviderSettings provider(String code) {
        if (code == null) {
            return null;
        }
        return load().providers().get(code.trim().toLowerCase());
    }

    @Override
    public String activeCode() {
        return load().active();
    }

    @Override
    public void invalidate() {
        snapshot = null;
        loadedAtMs = 0L;
    }

    private void append(List<AiModelCandidate> out, AiProviderSettings settings, String modelKey) {
        for (String model : modelOrder(settings, modelKey)) {
            boolean exists = out.stream()
                    .anyMatch(item -> item.provider().equals(settings.code()) && item.model().equals(model));
            if (!exists) {
                out.add(new AiModelCandidate(settings.code(), settings.baseUrl(), settings.apiKey(), model));
            }
        }
    }

    private void appendFallback(List<AiModelCandidate> out, String modelKey) {
        if (!properties.isConfigured() || blank(properties.getApiKey())) {
            return;
        }
        List<String> order = switch (modelKey == null ? "fast" : modelKey) {
            case "main" -> List.of(properties.getMainModel(), properties.getReviewModel(), properties.getFastModel());
            case "review" -> List.of(properties.getReviewModel(), properties.getMainModel(), properties.getFastModel());
            default -> List.of(properties.getFastModel(), properties.getMainModel());
        };
        for (String model : order) {
            if (!blank(model) && out.stream().noneMatch(item -> item.model().equals(model))) {
                out.add(new AiModelCandidate(FALLBACK_PROVIDER, properties.getBaseUrl(),
                        properties.getApiKey(), model));
            }
        }
    }

    private List<String> modelOrder(AiProviderSettings settings, String modelKey) {
        List<String> order = switch (modelKey == null ? "fast" : modelKey) {
            case "main" -> List.of(settings.mainModel(), settings.reviewModel(), settings.fastModel());
            case "review" -> List.of(settings.reviewModel(), settings.mainModel(), settings.fastModel());
            default -> List.of(settings.fastModel(), settings.mainModel());
        };
        List<String> models = new ArrayList<>();
        for (String model : order) {
            if (!blank(model) && !models.contains(model)) {
                models.add(model);
            }
        }
        return models;
    }

    private AiProviderSettings pick(Snapshot current, AiChatScene scene) {
        String routed = current.sceneRoutes().get(scene.name().toLowerCase());
        AiProviderSettings byRoute = routed == null ? null : current.providers().get(routed);
        if (byRoute != null && byRoute.usable()) {
            return byRoute;
        }
        AiProviderSettings active = current.providers().get(current.active());
        if (active != null && active.usable()) {
            return active;
        }
        for (AiProviderCode code : AiProviderCode.values()) {
            AiProviderSettings settings = current.providers().get(code.code());
            if (settings != null && settings.usable()) {
                return settings;
            }
        }
        return null;
    }

    private Snapshot load() {
        Snapshot cached = snapshot;
        long now = System.currentTimeMillis();
        if (cached != null && now - loadedAtMs < TTL_MS) {
            return cached;
        }
        synchronized (this) {
            if (snapshot != null && System.currentTimeMillis() - loadedAtMs < TTL_MS) {
                return snapshot;
            }
            Snapshot fresh = build();
            snapshot = fresh;
            loadedAtMs = System.currentTimeMillis();
            return fresh;
        }
    }

    private Snapshot build() {
        Map<String, SysAiProvider> rows = new LinkedHashMap<>();
        List<SysAiProvider> stored = providerMapper.selectList(null);
        if (stored != null) {
            for (SysAiProvider row : stored) {
                if (row.getProviderCode() != null) {
                    rows.put(row.getProviderCode().trim().toLowerCase(), row);
                }
            }
        }
        Map<String, AiProviderSettings> settings = new LinkedHashMap<>();
        for (AiProviderCode code : AiProviderCode.values()) {
            settings.put(code.code(), settingsOf(code, rows.get(code.code())));
        }
        Map<String, String> sceneRoutes = new LinkedHashMap<>();
        List<SysAiSceneRoute> routes = routeMapper.selectList(null);
        if (routes != null) {
            for (SysAiSceneRoute route : routes) {
                if (!blank(route.getScene()) && !blank(route.getProviderCode())) {
                    sceneRoutes.put(route.getScene().trim().toLowerCase(), route.getProviderCode().trim().toLowerCase());
                }
            }
        }
        return new Snapshot(settings, readActive(), sceneRoutes, properties.isConfigured());
    }

    private AiProviderSettings settingsOf(AiProviderCode code, SysAiProvider row) {
        AiModelProperties.ProviderProperties yml = properties.getProviders().get(code.code());
        String baseUrl = firstNonBlank(row == null ? null : row.getBaseUrl(), yml == null ? null : yml.getBaseUrl());
        String keyFromDb = row == null ? "" : keyCipher.decrypt(row.getApiKeyCipher());
        String apiKey = firstNonBlank(keyFromDb, yml == null ? null : yml.getApiKey());
        String fast = firstNonBlank(row == null ? null : row.getFastModel(), yml == null ? null : yml.getFastModel());
        String main = firstNonBlank(row == null ? null : row.getMainModel(), yml == null ? null : yml.getMainModel());
        String review = firstNonBlank(row == null ? null : row.getReviewModel(), yml == null ? null : yml.getReviewModel());
        boolean enabled = row == null || row.getEnabled() == null || row.getEnabled() == 1;
        return new AiProviderSettings(code.code(), code.label(), baseUrl, apiKey, fast, main, review, enabled);
    }

    private String readActive() {
        List<SysParam> params = TenantContext.runAs(TenantContext.DEFAULT_TENANT_ID,
                () -> paramMapper.selectParams(List.of(ACTIVE_KEY)));
        if (params != null) {
            for (SysParam param : params) {
                if (ACTIVE_KEY.equals(param.getParamKey()) && AiProviderCode.of(param.getParamValue()) != null) {
                    return AiProviderCode.of(param.getParamValue()).code();
                }
            }
        }
        AiProviderCode fallback = AiProviderCode.of(properties.getDefaultProvider());
        return fallback == null ? AiProviderCode.DEEPSEEK.code() : fallback.code();
    }

    private String firstNonBlank(String first, String second) {
        if (!blank(first)) {
            return first.trim();
        }
        return blank(second) ? "" : second.trim();
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

}
