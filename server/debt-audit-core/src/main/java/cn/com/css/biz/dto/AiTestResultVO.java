package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class AiTestResultVO {

    private String conclusion;
    private String basis;
    private String location;
    private BigDecimal confidence;
    private int attempts;
    private String outputJson;
    private String message;
}
