package cn.com.css.biz.service.impl;

import cn.com.css.biz.ai.AiConfidenceService;
import cn.com.css.biz.ai.component.SmallModelClient;
import cn.com.css.biz.config.SmallModelProperties;
import cn.com.css.biz.dto.DocClassifyRequest;
import cn.com.css.biz.dto.DocClassifyVO;
import cn.com.css.biz.service.DocClassifyService;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.mapper.SysDictItemMapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link DocClassifyService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class DocClassifyServiceImpl implements DocClassifyService {

    private static final Logger log = LoggerFactory.getLogger(DocClassifyService.class);
    private static final String DICT = "doc_material_type";
    private static final Map<String, List<String>> RULES = new LinkedHashMap<>();
    private static final Map<String, String> NAMES = Map.of(
            "IMPLEMENT_PLAN", "项目实施方案",
            "FINANCE_REPORT", "财务评估报告",
            "LEGAL_OPINION", "法律意见书",
            "OTHER", "其他材料");

    static {
        RULES.put("IMPLEMENT_PLAN", List.of("实施方案", "建设方案", "可研", "项目概况", "建设内容"));
        RULES.put("FINANCE_REPORT", List.of("财务", "收益", "评估报告", "测算", "收支", "专项债"));
        RULES.put("LEGAL_OPINION", List.of("法律意见", "意见书", "律师", "法律"));
    }

    private final SmallModelProperties properties;
    private final SmallModelClient client;
    private final ObjectMapper objectMapper;
    private final SysDictItemMapper dictItemMapper;
    private final AiConfidenceService confidenceService;

    @Override
    public DocClassifyVO classify(DocClassifyRequest request) {
        return classify(request == null ? null : request.getFileName(),
                request == null ? null : request.getText());
    }

    @Override
    public DocClassifyVO classify(String fileName, String text) {
        String name = fileName == null ? "" : fileName.trim();
        String body = text == null ? "" : text.trim();
        if (name.isEmpty() && body.isEmpty()) {
            throw new BizException("请提供材料名称或正文");
        }
        DocClassifyVO model = byModel(name, body);
        return model != null ? model : byRule(name + "\n" + body, null);
    }

    private DocClassifyVO byModel(String fileName, String text) {
        if (!client.isConfigured()) {
            return null;
        }
        String system = "你是专项债券申报材料分类器。只能从 IMPLEMENT_PLAN（项目实施方案）、FINANCE_REPORT（财务评估报告）、"
                + "LEGAL_OPINION（法律意见书）、OTHER（其他材料）四类中选择，只输出 JSON："
                + "{\"type\":\"IMPLEMENT_PLAN\",\"confidence\":0.0}";
        String user = "材料名称：" + (fileName.isEmpty() ? "—" : fileName)
                + "\n材料正文节选：\n" + (text.isEmpty() ? "—" : text.substring(0, Math.min(text.length(), 1200)));
        try {
            JsonNode node = objectMapper.readTree(stripFence(client.chat(properties.getClassifyModel(), system, user)));
            String type = node.path("type").asText("").trim().toUpperCase();
            if (!NAMES.containsKey(type)) {
                return byRule(fileName + "\n" + text, "模型返回未知类型，已按本地关键词判定");
            }
            BigDecimal confidence = BigDecimal.valueOf(
                    Math.max(0, Math.min(1, node.path("confidence").asDouble(0)))).setScale(4, RoundingMode.HALF_UP);
            double threshold = confidenceService.threshold(AiConfidenceService.SCENE_DOC_CLASSIFY);
            boolean manual = confidence.doubleValue() < threshold;
            DocClassifyVO vo = build(type, confidence, "MODEL", manual);
            if (manual) {
                vo.setNotice("分类置信度低于阈值 " + threshold + "，请人工确认材料类型");
            }
            return vo;
        } catch (RuntimeException | java.io.IOException e) {
            log.warn("文档分类模型不可用，回落关键词规则：{}", e.getMessage());
            return null;
        }
    }

    private DocClassifyVO byRule(String content, String notice) {
        String bestType = "OTHER";
        int bestHits = 0;
        for (Map.Entry<String, List<String>> entry : RULES.entrySet()) {
            int hits = 0;
            for (String keyword : entry.getValue()) {
                if (content.contains(keyword)) {
                    hits++;
                }
            }
            if (hits > bestHits) {
                bestHits = hits;
                bestType = entry.getKey();
            }
        }
        BigDecimal confidence = bestHits >= 2 ? BigDecimal.valueOf(0.80)
                : bestHits == 1 ? BigDecimal.valueOf(0.72) : BigDecimal.valueOf(0.40);
        DocClassifyVO vo = build(bestType, confidence, "RULE", bestHits == 0);
        String hint = notice != null ? notice
                : bestHits == 0 ? "未命中材料类型关键词，请人工指定类型"
                : bestHits == 1 ? "仅命中 1 个关键词，建议人工确认" : null;
        if (hint != null) {
            vo.setNotice(hint);
        }
        return vo;
    }

    private DocClassifyVO build(String type, BigDecimal confidence, String method, boolean manual) {
        DocClassifyVO vo = new DocClassifyVO();
        vo.setDocType(type);
        vo.setDocTypeName(dictName(type));
        vo.setConfidence(confidence);
        vo.setMethod(method);
        vo.setManualRequired(manual);
        return vo;
    }

    private String dictName(String code) {
        SysDictItem item = dictItemMapper.selectOne(new LambdaQueryWrapper<SysDictItem>()
                .eq(SysDictItem::getTypeCode, DICT)
                .eq(SysDictItem::getCode, code)
                .last("limit 1"));
        return item == null ? NAMES.getOrDefault(code, code) : item.getName();
    }

    private String stripFence(String content) {
        String text = content.trim();
        if (text.startsWith("```")) {
            int start = text.indexOf('{');
            int end = text.lastIndexOf('}');
            if (start >= 0 && end > start) {
                return text.substring(start, end + 1);
            }
        }
        return text;
    }
}
