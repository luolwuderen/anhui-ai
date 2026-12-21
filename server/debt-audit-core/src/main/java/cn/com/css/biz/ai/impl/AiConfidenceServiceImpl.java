package cn.com.css.biz.ai.impl;

import cn.com.css.biz.ai.AiConfidenceService;
import cn.com.css.biz.config.AiSimilarityProperties;
import cn.com.css.biz.config.SmallModelProperties;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link AiConfidenceService} 的默认实现。
 */
@Service
public class AiConfidenceServiceImpl implements AiConfidenceService {

    private static final Logger log = LoggerFactory.getLogger(AiConfidenceService.class);


    private static final String KEY_PREFIX = "ai.confidence.";
    private static final List<String> SCENES = List.of(
            SCENE_DOC_CLASSIFY, SCENE_SENSITIVE, SCENE_MULTIMODAL, SCENE_SIMILARITY);

    private final SmallModelProperties smallModelProperties;
    private final AiSimilarityProperties similarityProperties;
    private final SysParamMapper paramMapper;

    public AiConfidenceServiceImpl(SmallModelProperties smallModelProperties,
                               AiSimilarityProperties similarityProperties,
                               SysParamMapper paramMapper) {
        this.smallModelProperties = smallModelProperties;
        this.similarityProperties = similarityProperties;
        this.paramMapper = paramMapper;
    }

    @Override
    public double threshold(String scene) {
        double fallback = defaultOf(scene);
        String key = keyOf(scene);
        if (key == null) {
            return clamp(fallback);
        }
        String raw = readAll().get(key);
        return clamp(parse(raw, fallback));
    }

    private Map<String, String> readAll() {
        Map<String, String> values = new HashMap<>();
        List<SysParam> params = paramMapper.selectParams(
                SCENES.stream().map(this::keyOf).toList());
        if (params != null) {
            for (SysParam param : params) {
                if (param.getParamKey() != null && param.getParamValue() != null) {
                    values.put(param.getParamKey(), param.getParamValue().trim());
                }
            }
        }
        return values;
    }

    private String keyOf(String scene) {
        if (scene == null) {
            return null;
        }
        return switch (scene) {
            case SCENE_DOC_CLASSIFY, SCENE_SENSITIVE, SCENE_MULTIMODAL, SCENE_SIMILARITY -> KEY_PREFIX + scene;
            default -> null;
        };
    }

    private double defaultOf(String scene) {
        if (SCENE_SIMILARITY.equals(scene)) {
            return similarityProperties.getThreshold();
        }
        return smallModelProperties.getConfidenceThreshold();
    }

    private double parse(String raw, double fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Double.parseDouble(raw);
        } catch (NumberFormatException e) {
            log.warn("置信度阈值参数值非法，回落默认值：raw={}", raw);
            return fallback;
        }
    }

    private double clamp(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}
