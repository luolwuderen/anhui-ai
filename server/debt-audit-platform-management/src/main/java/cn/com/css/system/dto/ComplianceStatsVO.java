package cn.com.css.system.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ComplianceStatsVO {

    private long total;
    private long pass;
    private long fail;
    private long risk;
    private long pending;
    private long na;
    private long rectified;
    /** 符合率 = 符合 /（总数 - 不适用） */
    private BigDecimal rate;
}
