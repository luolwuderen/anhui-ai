package cn.com.css.biz.service.impl;

import cn.com.css.biz.ai.AiChatResult;
import cn.com.css.biz.ai.enums.AiChatScene;
import cn.com.css.biz.ai.AiModelGateway;
import cn.com.css.biz.ai.AiPromptDefaults;
import cn.com.css.biz.dto.AiPromptAbRequest;
import cn.com.css.biz.dto.AiPromptAbVO;
import cn.com.css.biz.dto.KbSearchResultVO;
import cn.com.css.biz.entity.BizAiPrompt;
import cn.com.css.biz.entity.BizAiPromptAb;
import cn.com.css.biz.entity.BizAiPromptAbDetail;
import cn.com.css.biz.entity.BizRagEvalCase;
import cn.com.css.biz.mapper.BizAiPromptAbDetailMapper;
import cn.com.css.biz.mapper.BizAiPromptAbMapper;
import cn.com.css.biz.mapper.BizAiPromptMapper;
import cn.com.css.biz.mapper.BizRagEvalCaseMapper;
import cn.com.css.biz.service.AiPromptAbService;
import cn.com.css.biz.service.AiPromptService;
import cn.com.css.biz.service.KbService;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.mapper.SysDictItemMapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link AiPromptAbService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class AiPromptAbServiceImpl implements AiPromptAbService {

    private static final int DEFAULT_LIMIT = 10;
    private static final int MAX_CASES = 20;
    private static final int DEFAULT_TOP_K = 5;
    private static final int MAX_TOP_K = 20;
    private static final int MAX_OUTPUT_CHARS = 4000;
    private static final int CONTEXT_MAX_CHARS = 3000;
    private static final int RECENT_LIMIT = 20;
    private static final String REFUSAL_MARK = "未提及";
    private static final DateTimeFormatter AB_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private final BizAiPromptMapper promptMapper;
    private final BizAiPromptAbMapper abMapper;
    private final BizAiPromptAbDetailMapper detailMapper;
    private final BizRagEvalCaseMapper caseMapper;
    private final KbService kbService;
    private final AiModelGateway gateway;
    private final SysDictItemMapper dictItemMapper;
    private final ObjectMapper objectMapper;
    private final AiPromptService promptService;

    @Transactional
    @Override
    public AiPromptAbVO run(AiPromptAbRequest request, String operator) {
        String mode = trim(request.getMode()).toUpperCase();
        if (!BizAiPromptAb.MODE_TRIAL.equals(mode) && !BizAiPromptAb.MODE_BATCH.equals(mode)) {
            throw new BizException("不支持的对比方式：" + mode);
        }
        String scene = trim(request.getScene());
        String variant = trim(request.getVariant());
        if (variant.isEmpty()) {
            variant = BizAiPrompt.VARIANT_DEFAULT;
        }
        if (!AiPromptDefaults.sceneSupported(scene) || !AiPromptDefaults.variants(scene).contains(variant)) {
            throw new BizException("提示词场景或变体未纳管：" + scene + "/" + variant);
        }
        BizAiPrompt base = prompt(request.getBasePromptId(), scene, variant, "基准");
        BizAiPrompt target = prompt(request.getTargetPromptId(), scene, variant, "对比");
        if (!gateway.isConfigured()) {
            throw new BizException("未接入模型通道（app.ai.base-url 为空），无法执行提示词对比");
        }
        boolean baseThinking = Boolean.TRUE.equals(request.getBaseThinking());
        boolean targetThinking = Boolean.TRUE.equals(request.getTargetThinking());
        AiChatScene chatScene = AiChatScene.valueOf(scene);
        LocalDateTime now = LocalDateTime.now();

        List<BizAiPromptAbDetail> details = BizAiPromptAb.MODE_TRIAL.equals(mode)
                ? trial(request, base, target, baseThinking, targetThinking, chatScene)
                : batch(request, base, target, baseThinking, targetThinking, chatScene);

        BizAiPromptAb ab = new BizAiPromptAb();
        ab.setAbNo("AB-" + now.format(AB_FORMAT));
        ab.setMode(mode);
        ab.setScene(scene);
        ab.setVariant(variant);
        ab.setBasePromptId(base.getId());
        ab.setBaseVersion(base.getVersion());
        ab.setBaseThinking(baseThinking ? 1 : 0);
        ab.setTargetPromptId(target.getId());
        ab.setTargetVersion(target.getVersion());
        ab.setTargetThinking(targetThinking ? 1 : 0);
        if (BizAiPromptAb.MODE_TRIAL.equals(mode)) {
            ab.setInputJson(writeJson(request.getInput()));
            ab.setNotice("试跑对比不做自动评分，请人工判读两侧输出");
        } else {
            ab.setNotice("批量指标按 RAG 评测问题集的期望要点统计，答案为模型真实输出");
        }
        aggregate(ab, details);
        ab.setOperator(operator);
        ab.setCreateTime(now);
        ab.setFinishTime(LocalDateTime.now());
        abMapper.insert(ab);
        for (BizAiPromptAbDetail detail : details) {
            detail.setAbId(ab.getId());
            detail.setCreateTime(now);
            detailMapper.insert(detail);
        }
        return toVO(ab, details, dictNames());
    }

    @Override
    public List<AiPromptAbVO> history(String scene) {
        String filter = trim(scene);
        List<BizAiPromptAb> rows = abMapper.selectList(new LambdaQueryWrapper<BizAiPromptAb>()
                .eq(!filter.isEmpty(), BizAiPromptAb::getScene, filter)
                .orderByDesc(BizAiPromptAb::getCreateTime)
                .orderByDesc(BizAiPromptAb::getId)
                .last("limit " + RECENT_LIMIT));
        DictNames names = dictNames();
        return rows.stream().map(row -> toVO(row, List.of(), names)).toList();
    }

    @Override
    public AiPromptAbVO detail(Long id) {
        BizAiPromptAb ab = id == null ? null : abMapper.selectById(id);
        if (ab == null) {
            throw new BizException("提示词对比记录不存在");
        }
        List<BizAiPromptAbDetail> details = detailMapper.selectList(new LambdaQueryWrapper<BizAiPromptAbDetail>()
                .eq(BizAiPromptAbDetail::getAbId, id)
                .orderByAsc(BizAiPromptAbDetail::getId));
        return toVO(ab, details, dictNames());
    }

    private List<BizAiPromptAbDetail> trial(AiPromptAbRequest request, BizAiPrompt base, BizAiPrompt target,
                                            boolean baseThinking, boolean targetThinking, AiChatScene scene) {
        Map<String, String> input = request.getInput() == null ? Map.of() : request.getInput();
        List<String> required = AiPromptDefaults.variables(base.getScene(), base.getVariant());
        List<String> missing = required.stream()
                .filter(item -> input.get(item) == null)
                .sorted().toList();
        if (!missing.isEmpty()) {
            throw new BizException("试跑输入缺少变量：" + String.join("、", missing));
        }
        AiChatResult baseResult = gateway.chat(scene, base.getSystemPrompt(),
                promptService.render(base.getUserTemplate(), input), baseThinking);
        AiChatResult targetResult = gateway.chat(scene, target.getSystemPrompt(),
                promptService.render(target.getUserTemplate(), input), targetThinking);
        BizAiPromptAbDetail detail = new BizAiPromptAbDetail();
        detail.setQuestion("试跑输入：" + summarize(input));
        fill(detail, baseResult, targetResult);
        return List.of(detail);
    }

    private List<BizAiPromptAbDetail> batch(AiPromptAbRequest request, BizAiPrompt base, BizAiPrompt target,
                                            boolean baseThinking, boolean targetThinking, AiChatScene scene) {
        if (!AiPromptDefaults.SCENE_QA.equals(base.getScene())
                || !BizAiPrompt.VARIANT_DEFAULT.equals(base.getVariant())) {
            throw new BizException("问题集批量对比仅支持 QA 场景通用提示词");
        }
        Long libId = request.getLibId();
        List<BizRagEvalCase> cases = caseMapper.selectList(new LambdaQueryWrapper<BizRagEvalCase>()
                        .eq(BizRagEvalCase::getStatus, BizRagEvalCase.STATUS_ENABLED)
                        .orderByAsc(BizRagEvalCase::getId))
                .stream()
                .filter(item -> libId == null || item.getLibId() == null || libId.equals(item.getLibId()))
                .toList();
        if (cases.isEmpty()) {
            throw new BizException("请先在 RAG 评测中维护启用的评测问题");
        }
        int limit = request.getLimit() == null ? DEFAULT_LIMIT
                : Math.min(Math.max(request.getLimit(), 1), MAX_CASES);
        int topK = request.getTopK() == null ? DEFAULT_TOP_K
                : Math.min(Math.max(request.getTopK(), 1), MAX_TOP_K);
        List<BizRagEvalCase> selected = cases.subList(0, Math.min(limit, cases.size()));
        List<BizAiPromptAbDetail> details = new ArrayList<>();
        for (BizRagEvalCase item : selected) {
            int caseTopK = item.getTopK() == null ? topK : Math.min(Math.max(item.getTopK(), 1), MAX_TOP_K);
            Long caseLibId = item.getLibId() != null ? item.getLibId() : libId;
            List<KbSearchResultVO> results = kbService.search(item.getQuestion(), caseLibId, caseTopK);
            Map<String, String> variables = Map.of(
                    "query", item.getQuestion(),
                    "context", context(results));
            AiChatResult baseResult = gateway.chat(scene, base.getSystemPrompt(),
                    promptService.render(base.getUserTemplate(), variables), baseThinking);
            AiChatResult targetResult = gateway.chat(scene, target.getSystemPrompt(),
                    promptService.render(target.getUserTemplate(), variables), targetThinking);
            List<String> keywords = splitKeywords(item.getExpectedKeywords());
            BizAiPromptAbDetail detail = new BizAiPromptAbDetail();
            detail.setCaseId(item.getId());
            detail.setQuestion(item.getQuestion());
            detail.setExpectedKeywords(item.getExpectedKeywords());
            detail.setBaseHitKeywords(covered(keywords, baseResult.content()));
            detail.setBaseKeywordTotal(keywords.size());
            detail.setBaseRefused(refused(baseResult.content()) ? 1 : 0);
            detail.setTargetHitKeywords(covered(keywords, targetResult.content()));
            detail.setTargetKeywordTotal(keywords.size());
            detail.setTargetRefused(refused(targetResult.content()) ? 1 : 0);
            fill(detail, baseResult, targetResult);
            details.add(detail);
        }
        return details;
    }

    private void fill(BizAiPromptAbDetail detail, AiChatResult base, AiChatResult target) {
        detail.setBaseOutput(truncate(base.content()));
        detail.setBaseLatencyMs((int) base.latencyMs());
        detail.setBaseTotalTokens(base.totalTokens());
        detail.setBaseReasoningTokens(base.reasoningTokens());
        detail.setTargetOutput(truncate(target.content()));
        detail.setTargetLatencyMs((int) target.latencyMs());
        detail.setTargetTotalTokens(target.totalTokens());
        detail.setTargetReasoningTokens(target.reasoningTokens());
    }

    private void aggregate(BizAiPromptAb ab, List<BizAiPromptAbDetail> details) {
        int total = details.size();
        ab.setCaseTotal(total);
        double baseRateSum = 0;
        double targetRateSum = 0;
        int baseRateCount = 0;
        int targetRateCount = 0;
        int baseFull = 0;
        int targetFull = 0;
        int baseRefusal = 0;
        int targetRefusal = 0;
        long baseLatency = 0;
        long targetLatency = 0;
        long baseTokens = 0;
        long targetTokens = 0;
        long baseReasoning = 0;
        long targetReasoning = 0;
        for (BizAiPromptAbDetail detail : details) {
            baseLatency += detail.getBaseLatencyMs() == null ? 0 : detail.getBaseLatencyMs();
            targetLatency += detail.getTargetLatencyMs() == null ? 0 : detail.getTargetLatencyMs();
            baseTokens += detail.getBaseTotalTokens() == null ? 0 : detail.getBaseTotalTokens();
            targetTokens += detail.getTargetTotalTokens() == null ? 0 : detail.getTargetTotalTokens();
            baseReasoning += detail.getBaseReasoningTokens() == null ? 0 : detail.getBaseReasoningTokens();
            targetReasoning += detail.getTargetReasoningTokens() == null ? 0 : detail.getTargetReasoningTokens();
            baseRefusal += detail.getBaseRefused() == null ? 0 : detail.getBaseRefused();
            targetRefusal += detail.getTargetRefused() == null ? 0 : detail.getTargetRefused();
            int baseTotal = detail.getBaseKeywordTotal() == null ? 0 : detail.getBaseKeywordTotal();
            int targetTotal = detail.getTargetKeywordTotal() == null ? 0 : detail.getTargetKeywordTotal();
            if (baseTotal > 0) {
                int hit = detail.getBaseHitKeywords() == null ? 0 : detail.getBaseHitKeywords();
                baseRateSum += (double) hit / baseTotal;
                baseRateCount++;
                if (hit >= baseTotal) {
                    baseFull++;
                }
            }
            if (targetTotal > 0) {
                int hit = detail.getTargetHitKeywords() == null ? 0 : detail.getTargetHitKeywords();
                targetRateSum += (double) hit / targetTotal;
                targetRateCount++;
                if (hit >= targetTotal) {
                    targetFull++;
                }
            }
        }
        ab.setBaseKeywordRate(baseRateCount == 0 ? null : rate(baseRateSum / baseRateCount));
        ab.setTargetKeywordRate(targetRateCount == 0 ? null : rate(targetRateSum / targetRateCount));
        ab.setBaseFullHitCount(baseFull);
        ab.setTargetFullHitCount(targetFull);
        ab.setBaseRefusalCount(baseRefusal);
        ab.setTargetRefusalCount(targetRefusal);
        ab.setBaseLatencyMs(total == 0 ? 0 : (int) (baseLatency / total));
        ab.setTargetLatencyMs(total == 0 ? 0 : (int) (targetLatency / total));
        ab.setBaseTotalTokens(total == 0 ? 0 : (int) (baseTokens / total));
        ab.setTargetTotalTokens(total == 0 ? 0 : (int) (targetTokens / total));
        ab.setBaseReasoningTokens(total == 0 ? 0 : (int) (baseReasoning / total));
        ab.setTargetReasoningTokens(total == 0 ? 0 : (int) (targetReasoning / total));
    }

    private AiPromptAbVO toVO(BizAiPromptAb ab, List<BizAiPromptAbDetail> details, DictNames names) {
        AiPromptAbVO vo = new AiPromptAbVO();
        vo.setId(ab.getId());
        vo.setAbNo(ab.getAbNo());
        vo.setMode(ab.getMode());
        vo.setModeName(names.modes().getOrDefault(ab.getMode(), ab.getMode()));
        vo.setScene(ab.getScene());
        vo.setSceneName(names.scenes().getOrDefault(ab.getScene(), ab.getScene()));
        vo.setVariant(ab.getVariant());
        vo.setVariantName(names.variants().getOrDefault(ab.getVariant(), ab.getVariant()));
        vo.setBaseVersion(ab.getBaseVersion());
        vo.setTargetVersion(ab.getTargetVersion());
        vo.setBaseThinking(ab.getBaseThinking() != null && ab.getBaseThinking() == 1);
        vo.setTargetThinking(ab.getTargetThinking() != null && ab.getTargetThinking() == 1);
        vo.setCaseTotal(ab.getCaseTotal());
        vo.setBaseKeywordRate(ab.getBaseKeywordRate());
        vo.setTargetKeywordRate(ab.getTargetKeywordRate());
        if (ab.getBaseKeywordRate() != null && ab.getTargetKeywordRate() != null) {
            vo.setKeywordRateDelta(ab.getTargetKeywordRate().subtract(ab.getBaseKeywordRate())
                    .multiply(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_UP));
        }
        vo.setBaseFullHitCount(ab.getBaseFullHitCount());
        vo.setTargetFullHitCount(ab.getTargetFullHitCount());
        vo.setBaseRefusalCount(ab.getBaseRefusalCount());
        vo.setTargetRefusalCount(ab.getTargetRefusalCount());
        vo.setBaseLatencyMs(ab.getBaseLatencyMs());
        vo.setTargetLatencyMs(ab.getTargetLatencyMs());
        vo.setBaseTotalTokens(ab.getBaseTotalTokens());
        vo.setTargetTotalTokens(ab.getTargetTotalTokens());
        vo.setBaseReasoningTokens(ab.getBaseReasoningTokens());
        vo.setTargetReasoningTokens(ab.getTargetReasoningTokens());
        vo.setNotice(ab.getNotice());
        vo.setOperator(ab.getOperator());
        vo.setCreateTime(ab.getCreateTime());
        for (BizAiPromptAbDetail detail : details) {
            AiPromptAbVO.Detail item = new AiPromptAbVO.Detail();
            item.setCaseId(detail.getCaseId());
            item.setQuestion(detail.getQuestion());
            item.setExpectedKeywords(detail.getExpectedKeywords());
            item.setBaseOutput(detail.getBaseOutput());
            item.setBaseHitKeywords(detail.getBaseHitKeywords());
            item.setBaseKeywordTotal(detail.getBaseKeywordTotal());
            item.setBaseKeywordRate(keywordRate(detail.getBaseHitKeywords(), detail.getBaseKeywordTotal()));
            item.setBaseRefused(detail.getBaseRefused() != null && detail.getBaseRefused() == 1);
            item.setBaseLatencyMs(detail.getBaseLatencyMs());
            item.setBaseTotalTokens(detail.getBaseTotalTokens());
            item.setBaseReasoningTokens(detail.getBaseReasoningTokens());
            item.setTargetOutput(detail.getTargetOutput());
            item.setTargetHitKeywords(detail.getTargetHitKeywords());
            item.setTargetKeywordTotal(detail.getTargetKeywordTotal());
            item.setTargetKeywordRate(keywordRate(detail.getTargetHitKeywords(), detail.getTargetKeywordTotal()));
            item.setTargetRefused(detail.getTargetRefused() != null && detail.getTargetRefused() == 1);
            item.setTargetLatencyMs(detail.getTargetLatencyMs());
            item.setTargetTotalTokens(detail.getTargetTotalTokens());
            item.setTargetReasoningTokens(detail.getTargetReasoningTokens());
            vo.getDetails().add(item);
        }
        return vo;
    }

    private BigDecimal keywordRate(Integer hit, Integer total) {
        if (total == null || total <= 0) {
            return null;
        }
        return rate((double) (hit == null ? 0 : hit) / total);
    }

    private BizAiPrompt prompt(Long id, String scene, String variant, String side) {
        BizAiPrompt entity = id == null ? null : promptMapper.selectById(id);
        if (entity == null) {
            throw new BizException("所选" + side + "提示词版本不存在");
        }
        if (!scene.equals(entity.getScene()) || !variant.equals(entity.getVariant())) {
            throw new BizException(side + "提示词版本与所选场景或变体不一致");
        }
        return entity;
    }

    private String context(List<KbSearchResultVO> results) {
        StringBuilder context = new StringBuilder();
        for (int i = 0; i < results.size(); i++) {
            KbSearchResultVO citation = results.get(i);
            StringBuilder segment = new StringBuilder();
            segment.append('[').append(i + 1).append("] 《").append(citation.getDocName()).append('》');
            if (citation.getPageNo() != null) {
                segment.append(" 第 ").append(citation.getPageNo()).append(" 页");
            }
            if (citation.getSection() != null && !citation.getSection().isBlank()) {
                segment.append(' ').append(citation.getSection());
            }
            segment.append('\n').append(citation.getContent()).append('\n');
            if (context.length() + segment.length() > CONTEXT_MAX_CHARS) {
                break;
            }
            context.append(segment);
        }
        return context.toString();
    }

    private int covered(List<String> keywords, String output) {
        if (output == null || output.isBlank()) {
            return 0;
        }
        int count = 0;
        for (String keyword : keywords) {
            if (output.contains(keyword)) {
                count++;
            }
        }
        return count;
    }

    private boolean refused(String output) {
        return output == null || output.isBlank() || output.contains(REFUSAL_MARK);
    }

    private List<String> splitKeywords(String keywords) {
        if (keywords == null || keywords.isBlank()) {
            return List.of();
        }
        return List.of(keywords.split("\\|")).stream()
                .map(String::trim).filter(item -> !item.isEmpty()).toList();
    }

    private String summarize(Map<String, String> input) {
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, String> entry : input.entrySet()) {
            if (text.length() > 0) {
                text.append("；");
            }
            text.append(entry.getKey()).append('=').append(entry.getValue());
        }
        return truncate(text.toString(), 200);
    }

    private String truncate(String text) {
        return truncate(text, MAX_OUTPUT_CHARS);
    }

    private String truncate(String text, int max) {
        if (text == null || text.length() <= max) {
            return text;
        }
        return text.substring(0, max) + "…（已截断）";
    }

    private String writeJson(Map<String, String> input) {
        try {
            return objectMapper.writeValueAsString(input == null ? Map.of() : input);
        } catch (JsonProcessingException e) {
            throw new BizException("试跑输入序列化失败：" + e.getMessage());
        }
    }

    private BigDecimal rate(double value) {
        return BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP);
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private DictNames dictNames() {
        Map<String, String> scenes = new HashMap<>();
        Map<String, String> variants = new HashMap<>();
        Map<String, String> modes = new HashMap<>();
        List<SysDictItem> items = dictItemMapper.selectList(new LambdaQueryWrapper<SysDictItem>()
                .in(SysDictItem::getTypeCode, List.of("ai_scene", "ai_prompt_variant", "ai_prompt_mode")));
        for (SysDictItem item : items) {
            if (item.getCode() == null || item.getName() == null) {
                continue;
            }
            switch (item.getTypeCode()) {
                case "ai_scene" -> scenes.put(item.getCode(), item.getName());
                case "ai_prompt_variant" -> variants.put(item.getCode(), item.getName());
                case "ai_prompt_mode" -> modes.put(item.getCode(), item.getName());
                default -> {
                }
            }
        }
        return new DictNames(scenes, variants, modes);
    }

    private record DictNames(Map<String, String> scenes, Map<String, String> variants,
                             Map<String, String> modes) {
    }
}
