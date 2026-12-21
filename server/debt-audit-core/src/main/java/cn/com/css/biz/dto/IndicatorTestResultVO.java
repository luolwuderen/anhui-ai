package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class IndicatorTestResultVO {

    private String mode;
    private String value;
    private String unit;
    private String sourceDoc;
    private Integer sourcePage;
    private String sourceFragment;
    private BigDecimal confidence;
    private long elapsedMs;
    private String message;
}
