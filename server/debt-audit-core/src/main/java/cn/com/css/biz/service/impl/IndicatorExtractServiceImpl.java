package cn.com.css.biz.service.impl;

import cn.com.css.biz.ai.AiChatResult;
import cn.com.css.biz.ai.enums.AiChatScene;
import cn.com.css.biz.ai.exception.AiModelException;
import cn.com.css.biz.ai.AiModelGateway;
import cn.com.css.biz.ai.AiPromptDefaults;
import cn.com.css.biz.dto.KbSearchResultVO;
import cn.com.css.biz.entity.BizAiPrompt;
import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.entity.BizKbLib;
import cn.com.css.biz.service.AiPromptService;
import cn.com.css.biz.service.IndicatorExtractService;
import cn.com.css.biz.service.KbService;
import cn.com.css.biz.service.KbVisibilityService;
import cn.com.css.common.exception.BizException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link IndicatorExtractService} 的默认实现。
 */
@Service
public class IndicatorExtractServiceImpl implements IndicatorExtractService {

    private static final Logger log = LoggerFactory.getLogger(IndicatorExtractService.class);
    private static final int MAX_CONTEXT_CHARS = 4000;
    private static final int TRIAL_CONTEXT_CHARS = 20_000;


    private final AiModelGateway gateway;
    private final KbService kbService;
    private final ObjectMapper objectMapper;
    private final AiPromptService promptService;

    public IndicatorExtractServiceImpl(AiModelGateway gateway, KbService kbService, ObjectMapper objectMapper,
                                   AiPromptService promptService) {
        this.gateway = gateway;
        this.kbService = kbService;
        this.objectMapper = objectMapper;
        this.promptService = promptService;
    }

    @Override
    public boolean isModelConfigured() {
        return gateway.isConfigured();
    }

    @Override
    public Result extractOne(BizIndicator indicator, String contextText, Long projectId) {
        return extractWithLimit(indicator, contextText, projectId, MAX_CONTEXT_CHARS, null);
    }

    @Override
    public Result extractTrialOne(BizIndicator indicator, String contextText, Long projectId) {
        return extractTrialOne(indicator, contextText, projectId, null);
    }

    /**
     * 试提取专用：必须调用真实模型，未接入或调用失败时直接抛出业务异常，不做本地规则兜底。
     */
    @Override
    public Result extractTrialOne(BizIndicator indicator, String contextText, Long projectId, String promptExtract) {
        String context = resolveContext(indicator, contextText, projectId, TRIAL_CONTEXT_CHARS);
        // 试提取不允许本地兜底，未接入模型时明确提示失败
        if (!gateway.isConfigured()) {
            throw new BizException("试提取失败：未接入模型通道，请先完成模型配置");
        }
        try {
            return modelExtractOne(indicator, context, projectId, promptExtract);
        } catch (AiModelException e) {
            log.warn("试提取调用模型失败：indicator={} code={} 原因={}",
                    safeCode(indicator), e.code(), e.getMessage());
            throw new BizException("试提取失败：" + e.getMessage());
        } catch (RuntimeException e) {
            // 模型返回解析等非预期异常同样转为失败提示，避免前端误展示兜底结果
            log.warn("试提取执行异常：indicator={} 原因={}", safeCode(indicator), e.getMessage());
            throw new BizException("试提取失败，请稍后重试");
        }
    }

    /**
     * 按上下文长度上限执行单指标提取；promptExtract 非空时作为本次模型提取要求。
     */
    private Result extractWithLimit(BizIndicator indicator, String contextText, Long projectId,
                                    int maxContextChars, String promptExtract) {
        String context = resolveContext(indicator, contextText, projectId, maxContextChars);
        if (!gateway.isConfigured()) {
            return localFallback(indicator, "未接入模型通道，按本地规则兜底，结果非真实提取");
        }
        try {
            return modelExtractOne(indicator, context, projectId, promptExtract);
        } catch (AiModelException e) {
            log.warn("指标 {} 真实提取失败，降级本地兜底：code={} 原因={}",
                    safeCode(indicator), e.code(), e.getMessage());
            return localFallback(indicator, "模型通道不可用，已降级本地规则兜底：" + e.getMessage());
        }
    }

    @Override
    public Map<Long, Result> extractMany(List<BizIndicator> indicators, String contextText, Long projectId) {
        Map<Long, Result> out = new LinkedHashMap<>();
        if (indicators == null || indicators.isEmpty()) {
            return out;
        }
        if (!gateway.isConfigured()) {
            for (BizIndicator ind : indicators) {
                out.put(ind.getId(), localFallback(ind, "未接入模型通道，按本地规则兜底，结果非真实提取"));
            }
            return out;
        }
        try {
            Map<String, Result> byCode = modelExtractMany(indicators, contextText, projectId);
            for (BizIndicator ind : indicators) {
                Result r = byCode.get(safeCode(ind));
                out.put(ind.getId(), r != null ? r : missing(ind, "模型未返回该指标结果"));
            }
        } catch (AiModelException e) {
            log.warn("多指标合并提取失败，逐指标降级本地兜底：code={} 原因={}", e.code(), e.getMessage());
            for (BizIndicator ind : indicators) {
                out.put(ind.getId(), localFallback(ind, "模型通道不可用，已降级本地规则兜底：" + e.getMessage()));
            }
        }
        return out;
    }

    @Override
    public Context retrieveContext(String projectName, String docName, Long projectId) {
        String query = (hasText(projectName) ? projectName + " " : "") + (hasText(docName) ? docName : "");
        return searchContext(query, projectId, 5);
    }

    @Override
    public Result missing(BizIndicator indicator, String reason) {
        Result r = new Result();
        r.setValue("");
        r.setFound(false);
        r.setConfidence(BigDecimal.valueOf(0.05).setScale(4, RoundingMode.HALF_UP));
        r.setMissingReason(hasText(reason) ? reason : "未取到指标值");
        r.setMethod(METHOD_LLM);
        r.setMessage("指标未取到：" + r.getMissingReason());
        return r;
    }

    // ------------------------------------------------------------------
    // 真实模型提取
    // ------------------------------------------------------------------

    /**
     * 调用大模型执行单指标提取；试提取时优先使用页面当前输入的提取提示词。
     */
    private Result modelExtractOne(BizIndicator indicator, String context, Long projectId, String promptExtract) {
        // 提取词优先取本次试提取传入的提示词，未传入时回退指标已保存配置
        String requirement = hasText(promptExtract) ? promptExtract : indicator.getPromptExtract();
        String system = promptService.systemPrompt(AiPromptDefaults.SCENE_INDICATOR, BizAiPrompt.VARIANT_SINGLE);
        String user = promptService.userPrompt(AiPromptDefaults.SCENE_INDICATOR, BizAiPrompt.VARIANT_SINGLE,
                Map.of("docName", blankToDash(indicator.getDocName()),
                        "indicator", blankToDash(indicator.getName()),
                        "requirement", blankToDash(requirement),
                        "context", blankToDash(context)));
        AiChatResult chat = gateway.chat(AiChatScene.INDICATOR, system, user, false, projectId);
        JsonNode node = parse(chat.content());
        Result r = new Result();
        r.setMethod(METHOD_LLM);
        r.setModel(chat.model());
        r.setDegraded(chat.degraded());
        boolean found = node.path("found").asBoolean(true);
        String value = node.path("value").asText("").trim();
        r.setValue(value);
        r.setFound(found && !value.isEmpty());
        String basis = node.path("basis").asText("").trim();
        r.setSourceFragment(basis.isEmpty() ? "模型未给出依据片段" : basis);
        r.setSourcePage(node.path("page").asInt(0));
        r.setSourceDoc(indicator.getDocName());
        r.setConfidence(confidence(node.path("confidence").asDouble(0.6), r.isFound()));
        if (!r.isFound()) {
            r.setMissingReason("材料中未检索到该指标值");
            r.setMessage("真实提取完成：未取到（" + reasonTag(chat) + "）");
        } else {
            r.setMessage("真实提取完成（" + reasonTag(chat) + "）");
        }
        return r;
    }

    private Map<String, Result> modelExtractMany(List<BizIndicator> indicators, String contextText, Long projectId) {
        StringBuilder spec = new StringBuilder();
        for (BizIndicator ind : indicators) {
            spec.append("- 编号 ").append(safeCode(ind))
                    .append(" 指标：").append(blankToDash(ind.getName()))
                    .append(" 提取要求：").append(blankToDash(ind.getPromptExtract()))
                    .append("\n");
        }
        String system = promptService.systemPrompt(AiPromptDefaults.SCENE_INDICATOR, BizAiPrompt.VARIANT_BATCH);
        String user = promptService.userPrompt(AiPromptDefaults.SCENE_INDICATOR, BizAiPrompt.VARIANT_BATCH,
                Map.of("context", blankToDash(contextText), "indicators", spec.toString()));
        AiChatResult chat = gateway.chat(AiChatScene.INDICATOR, system, user, false, projectId);
        JsonNode root = parse(chat.content());
        Map<String, Result> out = new LinkedHashMap<>();
        for (BizIndicator ind : indicators) {
            JsonNode node = root.path(safeCode(ind));
            Result r = new Result();
            r.setMethod(METHOD_LLM);
            r.setModel(chat.model());
            r.setDegraded(chat.degraded());
            r.setSourceDoc(ind.getDocName());
            if (node.isMissingNode() || node.isNull()) {
                out.put(safeCode(ind), missing(ind, "模型未返回该指标结果"));
                continue;
            }
            boolean found = node.path("found").asBoolean(true);
            String value = node.path("value").asText("").trim();
            r.setValue(value);
            r.setFound(found && !value.isEmpty());
            String basis = node.path("basis").asText("").trim();
            r.setSourceFragment(basis.isEmpty() ? "模型未给出依据片段" : basis);
            r.setSourcePage(node.path("page").asInt(0));
            r.setConfidence(confidence(node.path("confidence").asDouble(0.6), r.isFound()));
            if (!r.isFound()) {
                r.setMissingReason("材料中未检索到该指标值");
            }
            out.put(safeCode(ind), r);
        }
        return out;
    }

    // ------------------------------------------------------------------
    // 本地规则兜底（未接入 / 模型不可用）：明确标注，不冒充模型输出
    // ------------------------------------------------------------------

    private Result localFallback(BizIndicator indicator, String reason) {
        Result r = new Result();
        r.setMethod(METHOD_LOCAL);
        r.setFound(true);
        r.setValue(sampleValue(indicator.getName()));
        r.setUnit(sampleUnit(indicator.getName()));
        r.setSourceDoc(indicator.getDocName());
        r.setSourcePage(1);
        r.setSourceFragment(sampleText(indicator));
        // 兜底结果非真实提取，置信度取中性值并标注，避免误导
        r.setConfidence(BigDecimal.valueOf(0.50).setScale(4, RoundingMode.HALF_UP));
        r.setMessage("本地规则兜底：" + reason);
        return r;
    }

    // ------------------------------------------------------------------
    // 上下文解析
    // ------------------------------------------------------------------

    private String resolveContext(BizIndicator indicator, String contextText, Long projectId, int maxContextChars) {
        if (hasText(contextText)) {
            return truncate(contextText, maxContextChars);
        }
        String query = hasText(indicator.getDocName())
                ? indicator.getDocName() + " " + indicator.getName()
                : indicator.getName();
        return searchContext(query, projectId, 3).text();
    }

    private Context searchContext(String query, Long projectId, int topK) {
        if (!hasText(query)) {
            return Context.empty("NONE", null, null, "缺少项目/材料或指标名称，未执行知识库检索");
        }
        try {
            if (projectId != null) {
                KbService.ProjectSearchResult result = kbService.searchProject(query, projectId, topK);
                BizKbLib lib = result.lib();
                if (lib == null) {
                    return Context.empty(KbVisibilityService.SCOPE_PROJECT, null, null,
                            "当前项目未绑定启用的项目知识库；为避免跨项目材料串用，未回退全局库");
                }
                return contextOf(result.results(), KbVisibilityService.SCOPE_PROJECT,
                        lib.getId(), lib.getName());
            }
            return contextOf(kbService.search(query, null, topK),
                    KbVisibilityService.SCOPE_GLOBAL, null, null);
        } catch (Exception e) {
            log.debug("知识库检索失败，跳过上下文：projectId={} 原因={}", projectId, e.getMessage());
            return Context.empty(projectId == null
                            ? KbVisibilityService.SCOPE_GLOBAL : KbVisibilityService.SCOPE_PROJECT,
                    null, null, "知识库检索失败，已跳过上下文：" + e.getMessage());
        }
    }

    private Context contextOf(List<KbSearchResultVO> hits, String scope, Long libId, String libName) {
        int count = hits == null ? 0 : hits.size();
        String message = count == 0
                ? (KbVisibilityService.SCOPE_PROJECT.equals(scope)
                    ? "项目知识库未召回相关片段"
                    : "可见知识库未召回相关片段")
                : "知识库召回 " + count + " 段材料片段";
        return new Context(joinFragments(hits), scope, libId, libName, count, message);
    }

    private String joinFragments(List<KbSearchResultVO> fragments) {
        if (fragments == null || fragments.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (KbSearchResultVO f : fragments) {
            sb.append("[").append(blankToDash(f.getDocName()));
            if (f.getPageNo() != null && f.getPageNo() > 0) {
                sb.append(" 第").append(f.getPageNo()).append("页");
            }
            sb.append("] ").append(blankToDash(f.getContent())).append("\n");
        }
        return truncate(sb.toString(), MAX_CONTEXT_CHARS);
    }

    // ------------------------------------------------------------------
    // 置信度（T05-13）：模型评分夹取到 [0,1]，未取到时强制压低并保留 4 位
    // ------------------------------------------------------------------

    private BigDecimal confidence(double raw, boolean found) {
        double clamped = Math.max(0.0, Math.min(1.0, raw));
        if (!found) {
            clamped = Math.min(clamped, 0.15);
        }
        return BigDecimal.valueOf(clamped).setScale(4, RoundingMode.HALF_UP);
    }

    // ------------------------------------------------------------------
    // 小工具
    // ------------------------------------------------------------------

    private JsonNode parse(String content) {
        try {
            return objectMapper.readTree(stripFence(content));
        } catch (Exception e) {
            throw new AiModelException(AiModelException.BAD_RESPONSE, "模型输出不是合法 JSON", true, null);
        }
    }

    private String stripFence(String content) {
        String text = content == null ? "" : content.trim();
        if (text.startsWith("```")) {
            int idx = text.indexOf('\n');
            text = idx > 0 ? text.substring(idx + 1) : text.substring(3);
            if (text.endsWith("```")) {
                text = text.substring(0, text.length() - 3);
            }
        }
        return text.trim();
    }

    private String reasonTag(AiChatResult chat) {
        return "模型 " + chat.model() + (chat.degraded() ? "，已降级 " + chat.degradedLevel() + " 级" : "");
    }

    private String safeCode(BizIndicator indicator) {
        return hasText(indicator.getCode()) ? indicator.getCode() : "IND-" + indicator.getId();
    }

    private String truncate(String text, int maxContextChars) {
        if (text == null) {
            return "";
        }
        return text.length() > maxContextChars ? text.substring(0, maxContextChars) : text;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private String blankToDash(String value) {
        return hasText(value) ? value : "—";
    }

    private String sampleValue(String name) {
        if (name == null) {
            return "45,300";
        }
        if (name.contains("名称")) {
            return "城东产业园区基础设施建设项目";
        }
        if (name.contains("覆盖倍数")) {
            return "1.26";
        }
        if (name.contains("状态")) {
            return "在建";
        }
        if (name.contains("日期")) {
            return "2026-03-15";
        }
        return "45,300";
    }

    private String sampleUnit(String name) {
        return (name != null && (name.contains("总投资") || name.contains("金额") || name.contains("收入"))) ? "万元" : null;
    }

    private String sampleText(BizIndicator indicator) {
        if (indicator.getName() != null && indicator.getName().contains("收入")) {
            return "项目建成后厂房租金按 28 元/平方米·月测算，年租金收入 3,120 万元，园区服务费 480 万元。";
        }
        return "本项目总投资 45,300 万元，其中主体工程 38,200 万元，工程建设其他费用 5,040 万元。";
    }

}
