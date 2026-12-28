package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class RevenueBenchmarkSaveRequest {

    private Long id;

    @NotBlank(message = "收入类型不能为空")
    private String incomeType;

    private String dimensionCode;
    private String regionCode;
    private String regionName;
    private String priceUnit;

    @PositiveOrZero(message = "单价上限不能为负数")
    private BigDecimal priceUpperLimit;
    @PositiveOrZero(message = "基础车次费不能为负数")
    private BigDecimal baseFee;
    @PositiveOrZero(message = "费率不能为负数")
    private BigDecimal ratePerUnit;
    @PositiveOrZero(message = "使用率上限不能为负数")
    private BigDecimal rateUpperLimit;
    @PositiveOrZero(message = "规模上限不能为负数")
    private BigDecimal quantityUpperLimit;
    @PositiveOrZero(message = "月份上限不能为负数")
    private BigDecimal monthsMax;
    @PositiveOrZero(message = "增长上限不能为负数")
    private BigDecimal growthLimit;
    @PositiveOrZero(message = "历史平均收入不能为负数")
    private BigDecimal historicalAvgIncome;
    @PositiveOrZero(message = "年收入上限不能为负数")
    private BigDecimal incomeUpperLimit;

    private String sourceName;
    private String sourceUrl;
    private LocalDate effectiveDate;

    @NotBlank(message = "状态不能为空")
    private String status;

    private String remark;
}
