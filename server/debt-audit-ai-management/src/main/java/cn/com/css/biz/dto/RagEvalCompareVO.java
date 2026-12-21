package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * RAG 评测批次对比（T11-02）：两次批次指标差与逐题变化。
 *
 * <p>逐题按问题集 ID 对齐，问题集已删除时回落到问题文本；比率差为百分点（如 0.0500 表示 +5 个百分点）。
 * 任一侧引用准确率为空时不出差值，避免用 0 冒充「未参与统计」。
 */
@Data
public class RagEvalCompareVO {

    private RagEvalBoardVO.BatchMetric base;
    private RagEvalBoardVO.BatchMetric target;
    private Delta delta;
    private Counts counts = new Counts();
    /** 检索范围或召回条数不一致时的提示，空表示口径可比 */
    private List<String> warnings = new ArrayList<>();
    /** 逐题变化，按退化优先排序 */
    private List<CaseChange> items = new ArrayList<>();

    @Data
    public static class Delta {
        private BigDecimal hitRate;
        private BigDecimal recallRate;
        private BigDecimal citationAccuracy;
        private Integer avgLatencyMs;
        private Integer caseTotal;
    }

    @Data
    public static class Counts {
        /** 两批次都出现的题数 */
        private Integer common;
        private Integer newlyHit;
        private Integer newlyMiss;
        private Integer improved;
        private Integer declined;
        /** 两批次都未命中且要点覆盖无变化 */
        private Integer stillMiss;
        private Integer same;
        private Integer onlyInBase;
        private Integer onlyInTarget;
    }

    @Data
    public static class CaseChange {
        private String question;
        private Integer baseHit;
        private Integer targetHit;
        private BigDecimal baseRecall;
        private BigDecimal targetRecall;
        private Integer baseCitationOk;
        private Integer targetCitationOk;
        /** NEWLY_HIT/NEWLY_MISS/IMPROVED/DECLINED/SAME/ADDED/REMOVED */
        private String change;
    }
}
