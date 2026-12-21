package cn.com.css.biz.service.impl;

import cn.com.css.biz.ai.AiKeyCipher;
import cn.com.css.biz.ai.enums.AiServiceCode;
import cn.com.css.biz.ai.AiServiceProbe;
import cn.com.css.biz.config.AiSimilarityProperties;
import cn.com.css.biz.config.DocumentParseProperties;
import cn.com.css.biz.config.MilvusProperties;
import cn.com.css.biz.config.SmallModelProperties;
import cn.com.css.biz.dto.AiServiceSaveRequest;
import cn.com.css.biz.dto.AiServiceTestVO;
import cn.com.css.biz.dto.AiServiceVO;
import cn.com.css.biz.entity.SysAiService;
import cn.com.css.biz.mapper.SysAiServiceMapper;
import cn.com.css.biz.service.AiServiceConfigService;
import cn.com.css.common.exception.BizException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link AiServiceConfigService} 的默认实现。
 */
@Slf4j
@Service
public class AiServiceConfigServiceImpl implements AiServiceConfigService {

    private final SysAiServiceMapper serviceMapper;
    private final AiKeyCipher keyCipher;
    private final ObjectMapper objectMapper;
    private final AiServiceProbe probe;
    private final DocumentParseProperties parseProperties;
    private final SmallModelProperties smallModelProperties;
    private final AiSimilarityProperties similarityProperties;
    private final MilvusProperties milvusProperties;

    /** yml 基线快照：数据库清空地址或密钥后按此回落，避免运行时覆盖值被当成基线。 */
    private final String ymlParseBaseUrl;
    private final String ymlParseApiKey;
    private final String ymlParseModel;
    private final String ymlSmallBaseUrl;
    private final String ymlSmallApiKey;
    private final String ymlClassifyModel;
    private final String ymlSensitiveModel;
    private final String ymlMultimodalModel;
    private final String ymlSimilarityBaseUrl;
    private final String ymlSimilarityApiKey;
    private final String ymlSimilarityModel;
    private final double ymlSimilarityThreshold;
    private final String ymlMilvusBaseUrl;
    private final String ymlMilvusApiKey;
    private final String ymlMilvusCollection;
    private final int ymlMilvusDimension;

    public AiServiceConfigServiceImpl(SysAiServiceMapper serviceMapper, AiKeyCipher keyCipher,
                                  ObjectMapper objectMapper, AiServiceProbe probe,
                                  DocumentParseProperties parseProperties,
                                  SmallModelProperties smallModelProperties,
                                  AiSimilarityProperties similarityProperties,
                                  MilvusProperties milvusProperties) {
        this.serviceMapper = serviceMapper;
        this.keyCipher = keyCipher;
        this.objectMapper = objectMapper;
        this.probe = probe;
        this.parseProperties = parseProperties;
        this.smallModelProperties = smallModelProperties;
        this.similarityProperties = similarityProperties;
        this.milvusProperties = milvusProperties;
        this.ymlParseBaseUrl = parseProperties.getBaseUrl();
        this.ymlParseApiKey = parseProperties.getApiKey();
        this.ymlParseModel = parseProperties.getModel();
        this.ymlSmallBaseUrl = smallModelProperties.getBaseUrl();
        this.ymlSmallApiKey = smallModelProperties.getApiKey();
        this.ymlClassifyModel = smallModelProperties.getClassifyModel();
        this.ymlSensitiveModel = smallModelProperties.getSensitiveModel();
        this.ymlMultimodalModel = smallModelProperties.getMultimodalModel();
        this.ymlSimilarityBaseUrl = similarityProperties.getBaseUrl();
        this.ymlSimilarityApiKey = similarityProperties.getApiKey();
        this.ymlSimilarityModel = similarityProperties.getModel();
        this.ymlSimilarityThreshold = similarityProperties.getThreshold();
        this.ymlMilvusBaseUrl = milvusProperties.getBaseUrl();
        this.ymlMilvusApiKey = milvusProperties.getApiKey();
        this.ymlMilvusCollection = milvusProperties.getCollection();
        this.ymlMilvusDimension = milvusProperties.getDimension();
    }

    @EventListener(ApplicationReadyEvent.class)
    @Override
    public void applyOnStartup() {
        try {
            applyOverrides();
        } catch (RuntimeException e) {
            log.warn("AI 服务配置加载失败，暂按 yml 配置运行：{}", e.getMessage());
        }
    }

    @Override
    public List<AiServiceVO> overview() {
        Map<String, SysAiService> rows = rows();
        List<AiServiceVO> list = new ArrayList<>();
        for (AiServiceCode code : AiServiceCode.values()) {
            list.add(toVO(code, rows.get(code.code())));
        }
        return list;
    }

    @Transactional
    @Override
    public AiServiceVO save(String code, AiServiceSaveRequest request) {
        AiServiceCode service = requireService(code);
        if (request == null) {
            throw new BizException("配置内容不能为空");
        }
        if (request.getThreshold() != null
                && (request.getThreshold() <= 0 || request.getThreshold() > 1)) {
            throw new BizException("相似度阈值需大于 0 且不超过 1");
        }
        if (request.getDimension() != null
                && (request.getDimension() <= 0 || request.getDimension() > 8192)) {
            throw new BizException("向量维度需大于 0 且不超过 8192");
        }
        Map<String, SysAiService> rows = rows();
        SysAiService row = rows.get(service.code());
        boolean insert = row == null;
        if (insert) {
            row = new SysAiService();
            row.setServiceCode(service.code());
            row.setServiceName(service.label());
            row.setBaseUrl("");
            row.setApiKeyCipher("");
            row.setEnabled(1);
        }
        if (request.getBaseUrl() != null) {
            row.setBaseUrl(request.getBaseUrl().trim());
        }
        if (request.getEnabled() != null) {
            row.setEnabled(request.getEnabled() ? 1 : 0);
        }
        // 留空表示保持原密钥；填写新值则加密覆盖
        if (request.getApiKey() != null && !request.getApiKey().isBlank()) {
            row.setApiKeyCipher(keyCipher.encrypt(request.getApiKey()));
        }
        row.setConfigJson(writeConfig(service, row.getConfigJson(), request));
        row.setUpdateTime(LocalDateTime.now());
        if (insert) {
            serviceMapper.insert(row);
        } else {
            serviceMapper.updateById(row);
        }
        applyOverrides();
        return toVO(service, rows().get(service.code()));
    }

    @Override
    public AiServiceTestVO test(String code) {
        AiServiceCode service = requireService(code);
        Settings settings = effective(service, rows().get(service.code()));
        if (blank(settings.baseUrl())) {
            return new AiServiceTestVO(service.code(), "", false, 0L, "未配置接入地址，请先保存配置");
        }
        AiServiceProbe.Result result = switch (service) {
            case PARSE -> probe.probeParse(settings.baseUrl(), settings.apiKey());
            case SMALL_MODEL -> probe.probeSmallModel(settings.baseUrl(), settings.apiKey(),
                    settings.classifyModel());
            case SIMILARITY -> probe.probeSimilarity(settings.baseUrl(), settings.apiKey(),
                    settings.model());
            case MILVUS -> probe.probeMilvus(settings.baseUrl(), settings.apiKey());
        };
        return new AiServiceTestVO(service.code(), modelForTest(service, settings),
                result.success(), result.latencyMs(), result.message());
    }

    @Override
    public void applyOverrides() {
        Map<String, SysAiService> rows = rows();
        Settings parse = effective(AiServiceCode.PARSE, rows.get(AiServiceCode.PARSE.code()));
        parseProperties.setBaseUrl(nullToEmpty(parse.baseUrl()));
        parseProperties.setApiKey(nullToEmpty(parse.apiKey()));
        parseProperties.setModel(nullToEmpty(parse.model()));

        Settings small = effective(AiServiceCode.SMALL_MODEL, rows.get(AiServiceCode.SMALL_MODEL.code()));
        smallModelProperties.setBaseUrl(nullToEmpty(small.baseUrl()));
        smallModelProperties.setApiKey(nullToEmpty(small.apiKey()));
        smallModelProperties.setClassifyModel(nullToEmpty(small.classifyModel()));
        smallModelProperties.setSensitiveModel(nullToEmpty(small.sensitiveModel()));
        smallModelProperties.setMultimodalModel(nullToEmpty(small.multimodalModel()));

        Settings similarity = effective(AiServiceCode.SIMILARITY, rows.get(AiServiceCode.SIMILARITY.code()));
        similarityProperties.setBaseUrl(nullToEmpty(similarity.baseUrl()));
        similarityProperties.setApiKey(nullToEmpty(similarity.apiKey()));
        similarityProperties.setModel(nullToEmpty(similarity.model()));
        similarityProperties.setThreshold(similarity.threshold() == null
                ? ymlSimilarityThreshold : similarity.threshold());

        Settings milvus = effective(AiServiceCode.MILVUS, rows.get(AiServiceCode.MILVUS.code()));
        milvusProperties.setBaseUrl(nullToEmpty(milvus.baseUrl()));
        milvusProperties.setApiKey(nullToEmpty(milvus.apiKey()));
        milvusProperties.setCollection(nullToEmpty(milvus.collection()));
        milvusProperties.setDimension(milvus.dimension() == null
                ? ymlMilvusDimension : milvus.dimension());
    }

    private AiServiceVO toVO(AiServiceCode code, SysAiService row) {
        Settings settings = effective(code, row);
        AiServiceVO vo = new AiServiceVO();
        vo.setCode(code.code());
        vo.setName(code.label());
        vo.setBaseUrl(nullToEmpty(settings.baseUrl()));
        boolean configured = !blank(settings.apiKey());
        vo.setApiKeyConfigured(configured);
        vo.setApiKeyMasked(configured ? keyCipher.mask(settings.apiKey()) : "");
        vo.setEnabled(row == null || row.getEnabled() == null || row.getEnabled() == 1);
        vo.setUsable(vo.isEnabled() && !blank(settings.baseUrl()));
        vo.setModel(settings.model());
        vo.setClassifyModel(settings.classifyModel());
        vo.setSensitiveModel(settings.sensitiveModel());
        vo.setMultimodalModel(settings.multimodalModel());
        vo.setThreshold(settings.threshold());
        vo.setCollection(settings.collection());
        vo.setDimension(settings.dimension());
        return vo;
    }

    private Settings effective(AiServiceCode code, SysAiService row) {
        JsonNode config = readConfig(row == null ? null : row.getConfigJson());
        String baseUrl = firstNonBlank(row == null ? null : row.getBaseUrl(), ymlBaseUrl(code));
        String apiKey = firstNonBlank(row == null ? "" : keyCipher.decrypt(row.getApiKeyCipher()),
                ymlApiKey(code));
        return switch (code) {
            case PARSE -> new Settings(baseUrl, apiKey,
                    firstNonBlank(text(config, "model"), ymlParseModel), null, null, null, null,
                    null, null);
            case SMALL_MODEL -> new Settings(baseUrl, apiKey, null,
                    firstNonBlank(text(config, "classifyModel"), ymlClassifyModel),
                    firstNonBlank(text(config, "sensitiveModel"), ymlSensitiveModel),
                    firstNonBlank(text(config, "multimodalModel"), ymlMultimodalModel), null,
                    null, null);
            case SIMILARITY -> new Settings(baseUrl, apiKey,
                    firstNonBlank(text(config, "model"), ymlSimilarityModel), null, null, null,
                    config.has("threshold") && config.get("threshold").isNumber()
                            ? config.get("threshold").asDouble() : ymlSimilarityThreshold, null, null);
            case MILVUS -> new Settings(baseUrl, apiKey, null, null, null, null, null,
                    firstNonBlank(text(config, "collection"), ymlMilvusCollection),
                    config.has("dimension") && config.get("dimension").isInt()
                            ? config.get("dimension").asInt() : ymlMilvusDimension);
        };
    }

    private String writeConfig(AiServiceCode code, String existing, AiServiceSaveRequest request) {
        ObjectNode node = readConfig(existing) instanceof ObjectNode object ? object
                : objectMapper.createObjectNode();
        switch (code) {
            case PARSE -> {
                if (request.getModel() != null) {
                    node.put("model", request.getModel().trim());
                }
            }
            case SMALL_MODEL -> {
                if (request.getClassifyModel() != null) {
                    node.put("classifyModel", request.getClassifyModel().trim());
                }
                if (request.getSensitiveModel() != null) {
                    node.put("sensitiveModel", request.getSensitiveModel().trim());
                }
                if (request.getMultimodalModel() != null) {
                    node.put("multimodalModel", request.getMultimodalModel().trim());
                }
            }
            case SIMILARITY -> {
                if (request.getModel() != null) {
                    node.put("model", request.getModel().trim());
                }
                if (request.getThreshold() != null) {
                    node.put("threshold", request.getThreshold());
                }
            }
            case MILVUS -> {
                if (request.getCollection() != null) {
                    node.put("collection", request.getCollection().trim());
                }
                if (request.getDimension() != null) {
                    node.put("dimension", request.getDimension());
                }
            }
        }
        try {
            return objectMapper.writeValueAsString(node);
        } catch (Exception e) {
            throw new BizException("配置序列化失败");
        }
    }

    private JsonNode readConfig(String json) {
        if (blank(json)) {
            return objectMapper.createObjectNode();
        }
        try {
            JsonNode node = objectMapper.readTree(json);
            return node == null ? objectMapper.createObjectNode() : node;
        } catch (Exception e) {
            log.warn("AI 服务配置 JSON 解析失败，按空配置处理：{}", e.getMessage());
            return objectMapper.createObjectNode();
        }
    }

    private Map<String, SysAiService> rows() {
        Map<String, SysAiService> map = new LinkedHashMap<>();
        List<SysAiService> list = serviceMapper.selectList(null);
        if (list != null) {
            for (SysAiService row : list) {
                if (!blank(row.getServiceCode())) {
                    map.put(row.getServiceCode().trim().toLowerCase(), row);
                }
            }
        }
        return map;
    }

    private AiServiceCode requireService(String code) {
        AiServiceCode service = AiServiceCode.of(code);
        if (service == null) {
            throw new BizException("不支持的 AI 服务：" + code);
        }
        return service;
    }

    private String modelForTest(AiServiceCode code, Settings settings) {
        return switch (code) {
            case PARSE -> settings.model();
            case SMALL_MODEL -> settings.classifyModel();
            case SIMILARITY -> settings.model();
            case MILVUS -> settings.collection();
        };
    }

    private String ymlBaseUrl(AiServiceCode code) {
        return switch (code) {
            case PARSE -> ymlParseBaseUrl;
            case SMALL_MODEL -> ymlSmallBaseUrl;
            case SIMILARITY -> ymlSimilarityBaseUrl;
            case MILVUS -> ymlMilvusBaseUrl;
        };
    }

    private String ymlApiKey(AiServiceCode code) {
        return switch (code) {
            case PARSE -> ymlParseApiKey;
            case SMALL_MODEL -> ymlSmallApiKey;
            case SIMILARITY -> ymlSimilarityApiKey;
            case MILVUS -> ymlMilvusApiKey;
        };
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : value.asText();
    }

    private String firstNonBlank(String first, String second) {
        if (!blank(first)) {
            return first.trim();
        }
        return blank(second) ? "" : second.trim();
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    /** 单个服务生效配置（数据库优先，yml 兜底）。 */
    private record Settings(String baseUrl, String apiKey, String model, String classifyModel,
                            String sensitiveModel, String multimodalModel, Double threshold,
                            String collection, Integer dimension) {
    }
}
