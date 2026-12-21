package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * RAG 评测明细（T11-01）：逐题命中、要点召回与引用情况。
 */
@Data
@TableName("biz_rag_eval_detail")
public class BizRagEvalDetail {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long batchId;
    /** 问题集 ID，问题被删除后仍保留快照 */
    private Long caseId;
    private String question;
    private String expectedKeywords;
    private Integer topK;
    private Integer hit;
    private Integer hitKeywords;
    private Integer keywordTotal;
    private BigDecimal recallRate;
    /** 是否命中标准出处；未配置出处时为空 */
    private Integer citationOk;
    private Integer citedCount;
    private Integer expectedCited;
    private String topDocName;
    private String topSection;
    private BigDecimal topScore;
    private Integer latencyMs;
    private LocalDateTime createTime;
}
