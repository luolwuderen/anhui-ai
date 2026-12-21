package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * RAG 评测看板（T11-02）：最近批次指标、批次趋势与维度聚合。
 *
 * <p>聚合口径为「批次均值」：命中率/召回率/平均耗时按窗口内批次等权平均，
 * 引用准确率仅统计配置了标准出处的批次，避免把批次均值误读为题级加权结果。
 */
@Data
public class RagEvalBoardVO {

    private String generatedAt;
    /** 实际生效的窗口批次数 */
    private Integer limit;
    /** 最近一次批次指标，无批次时为空 */
    private BatchMetric latest;
    /** 批次趋势，按评测时间升序 */
    private List<BatchMetric> trend = new ArrayList<>();
    private List<Aggregate> byLib = new ArrayList<>();
    private List<Aggregate> byMethod = new ArrayList<>();

    /** 单批次指标快照 */
    @Data
    public static class BatchMetric {
        private Long id;
        private String batchNo;
        private LocalDateTime createTime;
        private Long libId;
        private String libName;
        private Integer topK;
        private Integer caseTotal;
        private Integer hitCount;
        private Integer missCount;
        private BigDecimal hitRate;
        private BigDecimal recallRate;
        /** 引用准确率，无配置标准出处的题目时为空 */
        private BigDecimal citationAccuracy;
        private Integer citationCaseCount;
        private String retrievalMethod;
        private String retrievalMethodName;
        private Integer avgLatencyMs;
    }

    /** 按知识库/检索方式聚合 */
    @Data
    public static class Aggregate {
        private String key;
        private String name;
        private Integer batchCount;
        /** 窗口内该维度批次题数合计，仅作规模参考 */
        private Integer caseTotal;
        private Integer hitCount;
        private BigDecimal hitRate;
        private BigDecimal recallRate;
        private BigDecimal citationAccuracy;
        /** 参与引用准确率的批次数 */
        private Integer citationBatchCount;
        private Integer avgLatencyMs;
    }
}
