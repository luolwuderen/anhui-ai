package cn.com.css.biz.service.impl;

import cn.com.css.biz.ai.component.SmallModelClient;
import cn.com.css.biz.config.SmallModelProperties;
import cn.com.css.biz.dto.SensitiveScanRequest;
import cn.com.css.biz.dto.SensitiveScanVO;
import cn.com.css.biz.entity.BizParseSensitiveHit;
import cn.com.css.biz.entity.BizSensitiveWord;
import cn.com.css.biz.mapper.BizParseSensitiveHitMapper;
import cn.com.css.biz.mapper.BizSensitiveWordMapper;
import cn.com.css.biz.service.SensitiveWordScanService;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link SensitiveWordScanService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class SensitiveWordScanServiceImpl implements SensitiveWordScanService {

    private static final Logger log = LoggerFactory.getLogger(SensitiveWordScanService.class);

    private final BizSensitiveWordMapper wordMapper;
    private final BizParseSensitiveHitMapper hitMapper;
    private final SmallModelClient client;
    private final SmallModelProperties properties;
    private final ObjectMapper objectMapper;

    @Transactional
    @Override
    public SensitiveScanVO scan(SensitiveScanRequest request) {
        String text = request == null || request.getText() == null ? "" : request.getText().trim();
        if (text.isEmpty()) {
            throw new BizException("请提供待扫描文本");
        }
        Map<String, SensitiveScanVO.Hit> hits = dictionaryHits(text);
        String method = "DICTIONARY";
        String notice = null;
        if (client.isConfigured()) {
            try {
                semanticHits(text, hits);
                method = "DICTIONARY+MODEL";
            } catch (RuntimeException | java.io.IOException e) {
                log.warn("敏感词语义命中不可用，按词库结果返回：{}", e.getMessage());
                notice = "语义命中不可用，已按词库扫描：" + e.getMessage();
            }
        } else {
            notice = "未部署敏感词语义模型（app.ai.small-model.base-url 为空），按词库扫描";
        }

        SensitiveScanVO vo = new SensitiveScanVO();
        vo.setHits(List.copyOf(hits.values()));
        vo.setTotal(vo.getHits().size());
        vo.setRedHits((int) vo.getHits().stream().filter(hit -> "RED".equals(hit.getLevel())).count());
        vo.setAmberHits(vo.getTotal() - vo.getRedHits());
        vo.setBlocked(vo.getHits().stream()
                .anyMatch(hit -> "RED".equals(hit.getLevel()) && "BLOCK".equals(hit.getAction())));
        vo.setMethod(method);
        vo.setNotice(notice);
        if (request.getParseTaskId() != null && !vo.getHits().isEmpty()) {
            persist(request.getParseTaskId(), vo.getHits());
        }
        return vo;
    }

    private Map<String, SensitiveScanVO.Hit> dictionaryHits(String text) {
        Map<String, SensitiveScanVO.Hit> hits = new LinkedHashMap<>();
        List<BizSensitiveWord> words = wordMapper.selectList(new LambdaQueryWrapper<BizSensitiveWord>()
                .eq(BizSensitiveWord::getStatus, 1));
        for (BizSensitiveWord word : words) {
            int index = text.indexOf(word.getWord());
            if (index < 0) {
                continue;
            }
            SensitiveScanVO.Hit hit = new SensitiveScanVO.Hit();
            hit.setWord(word.getWord());
            hit.setCategory(word.getCategory());
            hit.setLevel(word.getLevel());
            hit.setAction(word.getAction());
            hit.setSnippet(snippet(text, index, word.getWord().length()));
            hits.put(word.getWord(), hit);
        }
        return hits;
    }

    private void semanticHits(String text, Map<String, SensitiveScanVO.Hit> hits)
            throws java.io.IOException {
        String system = "你是专项债券材料红线和否决项检查器。判断文本是否包含虚假申报、重复申报、挪用资金、未批先建等红线表述，"
                + "只输出 JSON：{\"red\":true,\"words\":[\"命中的表述\"]}；未命中输出 {\"red\":false,\"words\":[]}";
        String content = client.chat(properties.getSensitiveModel(), system,
                text.substring(0, Math.min(text.length(), 2000)));
        JsonNode node = objectMapper.readTree(stripFence(content));
        if (!node.path("red").asBoolean(false)) {
            return;
        }
        for (JsonNode item : node.path("words")) {
            String word = item.asText("").trim();
            if (word.isEmpty() || hits.containsKey(word)) {
                continue;
            }
            SensitiveScanVO.Hit hit = new SensitiveScanVO.Hit();
            hit.setWord(word);
            hit.setCategory("RED_LINE");
            hit.setLevel("RED");
            hit.setAction("BLOCK");
            hit.setSnippet("模型语义命中：" + word);
            hits.put(word, hit);
        }
    }

    private void persist(Long parseTaskId, List<SensitiveScanVO.Hit> hits) {
        for (SensitiveScanVO.Hit hit : hits) {
            BizParseSensitiveHit row = new BizParseSensitiveHit();
            row.setParseTaskId(parseTaskId);
            row.setWord(hit.getWord());
            row.setCategory(hit.getCategory());
            row.setLevel(hit.getLevel());
            row.setAction(hit.getAction());
            row.setSnippet(hit.getSnippet());
            row.setCreateTime(LocalDateTime.now());
            hitMapper.insert(row);
        }
    }

    private String snippet(String text, int index, int length) {
        int start = Math.max(0, index - 15);
        int end = Math.min(text.length(), index + length + 15);
        return text.substring(start, end);
    }

    private String stripFence(String content) {
        String value = content.trim();
        int start = value.indexOf('{');
        int end = value.lastIndexOf('}');
        return start >= 0 && end > start ? value.substring(start, end + 1) : value;
    }
}
