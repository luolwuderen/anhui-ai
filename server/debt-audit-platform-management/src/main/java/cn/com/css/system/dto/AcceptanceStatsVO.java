package cn.com.css.system.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class AcceptanceStatsVO {

    private long total;
    private long pass;
    private long fail;
    private long blocked;
    private long pending;
    private long executed;
    /** 通过率 = 通过 / 已执行 */
    private BigDecimal passRate;
}
