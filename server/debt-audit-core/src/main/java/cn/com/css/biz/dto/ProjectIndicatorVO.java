package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 项目级指标提取值：按指标编码取最新轮次的最新一条记录。
 */
@Data
public class ProjectIndicatorVO {

    private String indicatorCode;
    private String indicatorName;
    private Integer roundNo;
    private String valueText;
    private String unit;
    private String sourceDoc;
    private Integer sourcePage;
    private String sourceFragment;
    private BigDecimal confidence;
    private String missingReason;
    private Integer corrected;
}
