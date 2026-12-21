package cn.com.css.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审计工作台查询条件：空白条件由服务层置空，SQL 侧按非空项拼接。
 */
@Data
public class AuditInsightQuery {

    private String keyword;
    private String module;
    private String username;
    private String result;
    private LocalDateTime start;
    private LocalDateTime end;
    private LocalDateTime trendStart;
    /** 夜间时段起始小时（含），默认 22。 */
    private Integer nightStart = 22;
    /** 夜间时段结束小时（不含），默认 6。 */
    private Integer nightEnd = 6;
    /** 仅非工作时间：非空时 SQL 追加夜间时段过滤。 */
    private Boolean nightOnly;
    /** 发生小时（0—23）：图表时段下钻时追加，仅明细与导出使用。 */
    private Integer hour;
}
