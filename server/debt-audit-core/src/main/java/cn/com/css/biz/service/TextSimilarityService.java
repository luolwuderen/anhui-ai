package cn.com.css.biz.service;

import cn.com.css.biz.dto.TextSimilarityRequest;
import cn.com.css.biz.dto.TextSimilarityVO;

import java.math.BigDecimal;

/**
 * 文本相似度比对（T05-17）：bge-small-zh 语义向量 + 编辑距离双通道，取较高分，
 * 语义服务未接入或异常时自动回落编辑距离，供指标一致性校验调用。
 */
public interface TextSimilarityService {

    TextSimilarityVO compare(TextSimilarityRequest request);

    /** 本地编辑距离相似度：1 - 距离/最长长度 */
    BigDecimal editSimilarity(String left, String right);
}
