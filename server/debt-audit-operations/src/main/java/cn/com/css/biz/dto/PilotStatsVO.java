package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class PilotStatsVO {

    private Integer total;
    private Integer draft;
    private Integer running;
    private Integer completed;
    private Integer projectTotal;
    private Integer sampleTotal;
    private BigDecimal avgConsistency;
    private BigDecimal avgDuration;
    private Integer avgP95;
}
