package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 提示词 A/B 对比结果（T11-03）：批次指标 + 逐题两侧输出。
 *
 * <p>试跑对比不做自动评分，仅保留耗时与 token；批量对比按 RAG 问题集期望要点统计覆盖率，
 * 未接入模型时直接报错，不伪造输出或指标。
 */
@Data
public class AiPromptAbVO {

    private Long id;
    private String abNo;
    private String mode;
    private String modeName;
    private String scene;
    private String sceneName;
    private String variant;
    private String variantName;
    private Integer baseVersion;
    private Integer targetVersion;
    private Boolean baseThinking;
    private Boolean targetThinking;
    private Integer caseTotal;
    private BigDecimal baseKeywordRate;
    private BigDecimal targetKeywordRate;
    /** 要点覆盖率差值（百分点），任一侧为空时为空 */
    private BigDecimal keywordRateDelta;
    private Integer baseFullHitCount;
    private Integer targetFullHitCount;
    private Integer baseRefusalCount;
    private Integer targetRefusalCount;
    private Integer baseLatencyMs;
    private Integer targetLatencyMs;
    private Integer baseTotalTokens;
    private Integer targetTotalTokens;
    private Integer baseReasoningTokens;
    private Integer targetReasoningTokens;
    private String notice;
    private String operator;
    private LocalDateTime createTime;
    private List<Detail> details = new ArrayList<>();

    @Data
    public static class Detail {
        private Long caseId;
        private String question;
        private String expectedKeywords;
        private String baseOutput;
        private Integer baseHitKeywords;
        private Integer baseKeywordTotal;
        private BigDecimal baseKeywordRate;
        private Boolean baseRefused;
        private Integer baseLatencyMs;
        private Integer baseTotalTokens;
        private Integer baseReasoningTokens;
        private String targetOutput;
        private Integer targetHitKeywords;
        private Integer targetKeywordTotal;
        private BigDecimal targetKeywordRate;
        private Boolean targetRefused;
        private Integer targetLatencyMs;
        private Integer targetTotalTokens;
        private Integer targetReasoningTokens;
    }
}
