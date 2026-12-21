package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 提示词 A/B 对比批次（T11-03）：试跑对比或 RAG 问题集批量对比的指标快照。
 */
@Data
@TableName("biz_ai_prompt_ab")
public class BizAiPromptAb {

    public static final String MODE_TRIAL = "TRIAL";
    public static final String MODE_BATCH = "BATCH";

    @TableId(type = IdType.AUTO)
    private Long id;
    private String abNo;
    private String mode;
    private String scene;
    private String variant;
    private Long basePromptId;
    private Integer baseVersion;
    private Integer baseThinking;
    private Long targetPromptId;
    private Integer targetVersion;
    private Integer targetThinking;
    /** 试跑输入变量快照（JSON） */
    private String inputJson;
    private Integer caseTotal;
    private BigDecimal baseKeywordRate;
    private BigDecimal targetKeywordRate;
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
    private LocalDateTime finishTime;
}
