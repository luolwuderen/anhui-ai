package cn.com.css.biz.service.impl;

import cn.com.css.biz.ai.AiConfidenceService;
import cn.com.css.biz.ai.component.SmallModelClient;
import cn.com.css.biz.config.SmallModelProperties;
import cn.com.css.biz.dto.MultimodalRequest;
import cn.com.css.biz.dto.MultimodalVO;
import cn.com.css.biz.dto.TextSimilarityRequest;
import cn.com.css.biz.dto.TextSimilarityVO;
import cn.com.css.biz.service.MultimodalParseService;
import cn.com.css.biz.service.TextSimilarityService;
import cn.com.css.common.exception.BizException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Iterator;
import java.util.Map;

/**
 * {@link MultimodalParseService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class MultimodalParseServiceImpl implements MultimodalParseService {

    private static final Logger log = LoggerFactory.getLogger(MultimodalParseService.class);

    private final SmallModelProperties properties;
    private final SmallModelClient client;
    private final ObjectMapper objectMapper;
    private final TextSimilarityService similarityService;
    private final AiConfidenceService confidenceService;

    @Override
    public MultimodalVO analyze(MultimodalRequest request) {
        if (request == null || ((request.getImageUrl() == null || request.getImageUrl().isBlank())
                && (request.getHeaderText() == null || request.getHeaderText().isBlank()))) {
            throw new BizException("请提供图表页图片地址或章面文字");
        }
        MultimodalVO vo = new MultimodalVO();
        compareHeader(request, vo);

        if (!client.isConfigured()) {
            vo.setMethod("MANUAL");
            vo.setManualRequired(true);
            vo.setNotice("未部署多模态模型（Qwen2.5-VL-3B），图表页关键字段转人工确认");
            return vo;
        }
        if (request.getImageUrl() == null || request.getImageUrl().isBlank()) {
            vo.setMethod("MANUAL");
            vo.setManualRequired(true);
            vo.setNotice("缺少图表页图片地址，转人工确认");
            return vo;
        }
        try {
            JsonNode node = objectMapper.readTree(stripFence(client.chatWithImage(
                    properties.getMultimodalModel(), systemPrompt(), userPrompt(request), request.getImageUrl())));
            JsonNode fields = node.path("fields");
            Iterator<Map.Entry<String, JsonNode>> iterator = fields.fields();
            while (iterator.hasNext()) {
                Map.Entry<String, JsonNode> entry = iterator.next();
                if (!entry.getValue().isNull()) {
                    vo.getFields().put(entry.getKey(), entry.getValue().asText());
                }
            }
            BigDecimal confidence = BigDecimal.valueOf(
                    Math.max(0, Math.min(1, node.path("confidence").asDouble(0)))).setScale(4, RoundingMode.HALF_UP);
            vo.setConfidence(confidence);
            vo.setMethod("MODEL");
            double threshold = confidenceService.threshold(AiConfidenceService.SCENE_MULTIMODAL);
            vo.setManualRequired(confidence.doubleValue() < threshold);
            if (vo.isManualRequired()) {
                vo.setNotice("图表页识别置信度低于阈值 " + threshold + "，请人工核对关键字段");
            }
        } catch (RuntimeException | java.io.IOException e) {
            log.warn("多模态模型不可用，转人工：{}", e.getMessage());
            vo.setMethod("MANUAL");
            vo.setManualRequired(true);
            vo.setNotice("多模态模型调用失败，已转人工：" + e.getMessage());
        }
        return vo;
    }

    /** 章面文字与申报单位比对：复用文本相似度双通道 */
    private void compareHeader(MultimodalRequest request, MultimodalVO vo) {
        if (request.getHeaderText() == null || request.getHeaderText().isBlank()
                || request.getDeclaredUnit() == null || request.getDeclaredUnit().isBlank()) {
            return;
        }
        TextSimilarityRequest similarity = new TextSimilarityRequest();
        similarity.setLeftText(request.getHeaderText());
        similarity.setRightText(request.getDeclaredUnit());
        TextSimilarityVO result = similarityService.compare(similarity);
        vo.setHeaderScore(result.getScore());
        vo.setHeaderMatched(result.isMatched());
    }

    private String systemPrompt() {
        return "你是专项债券申报材料的图表页识别助手。读取图片中的表格与图表，按用户要求输出 JSON："
                + "{\"fields\":{\"字段名\":\"值\"},\"confidence\":0.0}；无法识别的字段填 null，不要输出其他内容。";
    }

    private String userPrompt(MultimodalRequest request) {
        String fields = request.getPrompt() == null || request.getPrompt().isBlank()
                ? "总投资、建设内容、资本金比例、收益测算" : request.getPrompt();
        return "请抽取以下字段：" + fields;
    }

    private String stripFence(String content) {
        String value = content.trim();
        int start = value.indexOf('{');
        int end = value.lastIndexOf('}');
        return start >= 0 && end > start ? value.substring(start, end + 1) : value;
    }
}
