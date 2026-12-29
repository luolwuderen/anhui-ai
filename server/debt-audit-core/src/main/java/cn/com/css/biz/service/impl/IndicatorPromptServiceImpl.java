package cn.com.css.biz.service.impl;

import cn.com.css.biz.ai.AiChatResult;
import cn.com.css.biz.ai.AiModelGateway;
import cn.com.css.biz.ai.enums.AiChatScene;
import cn.com.css.biz.ai.exception.AiModelException;
import cn.com.css.biz.dto.IndicatorPromptPolishRequest;
import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.mapper.BizIndicatorMapper;
import cn.com.css.biz.service.IndicatorPromptService;
import cn.com.css.common.exception.BizException;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * {@link IndicatorPromptService} 的默认实现：复用 INDICATOR 快通道模型生成提取提示词。
 */
@Service
@RequiredArgsConstructor
public class IndicatorPromptServiceImpl implements IndicatorPromptService {

    private static final Logger log = LoggerFactory.getLogger(IndicatorPromptService.class);

    /** 美化结果最大长度，避免模型返回过长文本撑大输入框 */
    private static final int MAX_PROMPT_CHARS = 500;
    /** 片段提取方式中文名称映射，兼容历史中文值与字典编码 */
    private static final String FRAGMENT_KB = "KB";
    private static final String FRAGMENT_LONG_TEXT = "LONG_TEXT";
    private static final String FRAGMENT_SEAL = "SEAL";
    private static final String LABEL_KB = "知识库检索";
    private static final String LABEL_LONG_TEXT = "长文本检索";
    private static final String LABEL_SEAL = "印章识别";
    /** 提示词为空时给模型的占位说明 */
    private static final String EMPTY_PROMPT_HINT = "（空，请根据指标信息生成）";

    /** 系统提示词固定在代码中，不纳入提示词版本管理 */
    private static final String SYSTEM_PROMPT = ""
            + "你是专项债券项目审核领域的提示词优化专家。请将用户提供的“指标提取提示词”改写为清晰、可执行的指标提取要求，"
            + "供另一个大模型从项目材料中提取指标值。要求：\n"
            + "1. 只输出优化后的提示词正文，不要输出解释、标题、Markdown 代码块或引号。\n"
            + "2. 明确指标口径、金额或数量单位、时间范围或报告期、汇总或计算方式，以及材料未提及或存在多个候选值时的处理方式。\n"
            + "3. 保留用户原意，不得编造业务口径；当用户提示词为空时，根据指标名称、编码和材料来源等信息生成一段完整提示词。\n"
            + "4. 语言简洁专业，控制在 300 字以内。";

    private final BizIndicatorMapper indicatorMapper;
    private final AiModelGateway gateway;

    @Override
    public String beautify(Long indicatorId, IndicatorPromptPolishRequest request) {
        // 校验指标存在且为大模型提取方式，SQL 指标不涉及提取提示词
        BizIndicator indicator = indicatorMapper.selectById(indicatorId);
        if (indicator == null) {
            throw new BizException("指标不存在");
        }
        if (!BizIndicator.MODE_LLM.equals(indicator.getExtractMode())) {
            throw new BizException("仅大模型提取方式支持 AI 美化提示词");
        }
        if (!gateway.isConfigured()) {
            throw new BizException("AI 美化失败：未接入模型通道，请先完成模型配置");
        }

        String indicatorName = firstNonBlank(request == null ? null : request.getName(), indicator.getName());
        String fragmentMode = firstNonBlank(request == null ? null : request.getFragmentMode(),
                indicator.getFragmentMode());
        String currentPrompt = request == null || request.getPromptExtract() == null
                ? "" : request.getPromptExtract().trim();

        AiChatResult chat;
        try {
            chat = gateway.chat(AiChatScene.INDICATOR, SYSTEM_PROMPT, buildUserPrompt(
                    indicator, indicatorName, fragmentMode, currentPrompt));
        } catch (AiModelException e) {
            log.warn("AI 美化指标提示词失败：indicator={} code={} 原因={}",
                    safeCode(indicator), e.code(), e.getMessage());
            throw new BizException("AI 美化失败：" + e.getMessage());
        } catch (RuntimeException e) {
            log.warn("AI 美化指标提示词异常：indicator={} 原因={}", safeCode(indicator), e.getMessage());
            throw new BizException("AI 美化失败，请稍后重试");
        }

        String polished = cleanContent(chat == null ? null : chat.content());
        if (polished.isEmpty()) {
            throw new BizException("AI 美化失败：模型未返回有效内容");
        }
        // 超出长度上限时截断，避免极端输出影响页面展示与后续提取
        return polished.length() > MAX_PROMPT_CHARS ? polished.substring(0, MAX_PROMPT_CHARS) : polished;
    }

    /**
     * 组装用户提示词，包含指标基础信息、片段提取方式与当前提示词。
     */
    private String buildUserPrompt(BizIndicator indicator, String indicatorName,
                                   String fragmentMode, String currentPrompt) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("指标名称：").append(blankToDash(indicatorName)).append('\n');
        prompt.append("指标编码：").append(blankToDash(indicator.getCode())).append('\n');
        prompt.append("材料名称：").append(blankToDash(indicator.getDocName())).append('\n');
        prompt.append("片段提取方式：").append(fragmentLabel(fragmentMode)).append('\n');
        prompt.append("当前提示词：").append(currentPrompt.isEmpty() ? EMPTY_PROMPT_HINT : currentPrompt);
        return prompt.toString();
    }

    /**
     * 清洗模型输出：去掉 Markdown 代码块包裹、首尾空白与成对引号。
     */
    private String cleanContent(String content) {
        String text = content == null ? "" : content.trim();
        // 去掉模型偶发的 ``` 代码块围栏
        if (text.startsWith("```")) {
            int lineEnd = text.indexOf('\n');
            text = lineEnd > 0 ? text.substring(lineEnd + 1) : text.substring(3);
            if (text.endsWith("```")) {
                text = text.substring(0, text.length() - 3);
            }
            text = text.trim();
        }
        // 去掉整体包裹的成对引号
        if (text.length() >= 2) {
            char first = text.charAt(0);
            char last = text.charAt(text.length() - 1);
            boolean pairedQuote = (first == '"' && last == '"')
                    || (first == '\'' && last == '\'')
                    || (first == '“' && last == '”');
            if (pairedQuote) {
                text = text.substring(1, text.length() - 1).trim();
            }
        }
        return text;
    }

    /**
     * 将片段提取方式编码转换为中文名称，未知编码原样返回。
     */
    private String fragmentLabel(String fragmentMode) {
        String mode = fragmentMode == null ? "" : fragmentMode.trim();
        if (mode.isEmpty() || FRAGMENT_KB.equals(mode) || LABEL_KB.equals(mode)) {
            return LABEL_KB;
        }
        if (FRAGMENT_LONG_TEXT.equals(mode) || LABEL_LONG_TEXT.equals(mode)) {
            return LABEL_LONG_TEXT;
        }
        if (FRAGMENT_SEAL.equals(mode) || LABEL_SEAL.equals(mode)) {
            return LABEL_SEAL;
        }
        return mode;
    }

    private String firstNonBlank(String preferred, String fallback) {
        return hasText(preferred) ? preferred.trim() : fallback;
    }

    private String safeCode(BizIndicator indicator) {
        return hasText(indicator.getCode()) ? indicator.getCode() : "IND-" + indicator.getId();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private String blankToDash(String value) {
        return hasText(value) ? value : "—";
    }
}
