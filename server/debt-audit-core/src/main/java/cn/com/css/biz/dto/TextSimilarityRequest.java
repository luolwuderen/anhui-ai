package cn.com.css.biz.dto;

import lombok.Data;

@Data
public class TextSimilarityRequest {

    private String leftText;
    private String rightText;

    /** 可选：覆盖默认阈值（0—1） */
    private Double threshold;
}
