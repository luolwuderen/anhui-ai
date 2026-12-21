package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 提示词 A/B 对比明细（T11-03）：逐题或单次试跑的两侧输出、耗时与要点覆盖。
 */
@Data
@TableName("biz_ai_prompt_ab_detail")
public class BizAiPromptAbDetail {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long abId;
    private Long caseId;
    private String question;
    private String expectedKeywords;
    private String baseOutput;
    private Integer baseHitKeywords;
    private Integer baseKeywordTotal;
    private Integer baseRefused;
    private Integer baseLatencyMs;
    private Integer baseTotalTokens;
    private Integer baseReasoningTokens;
    private String targetOutput;
    private Integer targetHitKeywords;
    private Integer targetKeywordTotal;
    private Integer targetRefused;
    private Integer targetLatencyMs;
    private Integer targetTotalTokens;
    private Integer targetReasoningTokens;
    private LocalDateTime createTime;
}
