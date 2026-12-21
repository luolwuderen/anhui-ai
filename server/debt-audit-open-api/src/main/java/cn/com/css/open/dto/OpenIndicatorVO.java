package cn.com.css.open.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 开放接口指标值视图（T11-13）：返回最近一轮执行提取的指标值与缺口原因。
 */
@Data
public class OpenIndicatorVO {

    private Long projectId;
    private Integer roundNo;
    private String indicatorCode;
    private String indicatorName;
    private String valueText;
    private String unit;
    private BigDecimal confidence;
    /** 未提取到时的缺失原因 */
    private String missingReason;
    private Integer corrected;
}
