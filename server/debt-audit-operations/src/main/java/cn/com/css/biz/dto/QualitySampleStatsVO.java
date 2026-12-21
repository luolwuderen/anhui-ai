package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class QualitySampleStatsVO {

    private Integer total;
    private Integer done;
    private Integer pending;
    private Integer consistent;
    private Integer inconsistent;
    private BigDecimal rate;
}
