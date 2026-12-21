package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 文本相似度比对结果：语义通道与编辑距离双通道，取较高分作为判定依据。
 */
@Data
public class TextSimilarityVO {

    private BigDecimal score;
    private BigDecimal semanticScore;
    private BigDecimal editScore;
    private BigDecimal threshold;
    private boolean matched;
    /** SEMANTIC 语义模型 / EDIT 编辑距离兜底 */
    private String method;
    /** 语义模型不可用而回落编辑距离时为 true */
    private boolean degraded;
    private String notice;
    private int leftLength;
    private int rightLength;
}
