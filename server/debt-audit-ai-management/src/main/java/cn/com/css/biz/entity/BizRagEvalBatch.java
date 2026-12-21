package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * RAG 评测批次（T11-01）：一次评测的汇总指标快照。
 */
@Data
@TableName("biz_rag_eval_batch")
public class BizRagEvalBatch {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String batchNo;
    private Long libId;
    private Integer topK;
    private Integer caseTotal;
    private Integer hitCount;
    private Integer missCount;
    private BigDecimal hitRate;
    private BigDecimal recallRate;
    /** 引用准确率：仅统计配置了标准出处的题目，无此类题目时为空 */
    private BigDecimal citationAccuracy;
    private Integer citationCaseCount;
    /** 检索方式 HYBRID/KEYWORD/空（无检索结果） */
    private String retrievalMethod;
    private Integer avgLatencyMs;
    private String operator;
    private LocalDateTime createTime;
    private LocalDateTime finishTime;
}
