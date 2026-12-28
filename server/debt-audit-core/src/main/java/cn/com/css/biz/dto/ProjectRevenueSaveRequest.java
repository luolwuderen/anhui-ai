package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ProjectRevenueSaveRequest {

    private Long id;

    @NotBlank(message = "收入类型不能为空")
    private String incomeType;

    private String dimensionCode;

    @NotBlank(message = "测算年度不能为空")
    @Pattern(regexp = "\\d{4}(?:[-/]\\d{4})?", message = "测算年度格式不正确，示例：2026 或 2026-2027")
    private String incomeYear;

    private String priceUnit;
    @PositiveOrZero(message = "单价不能为负数")
    private BigDecimal unitPrice;
    @PositiveOrZero(message = "数量不能为负数")
    private BigDecimal quantity;
    @PositiveOrZero(message = "规模不能为负数")
    private BigDecimal scaleAmount;
    @PositiveOrZero(message = "使用率不能为负数")
    private BigDecimal usageRate;
    @PositiveOrZero(message = "周转次数不能为负数")
    private BigDecimal turnoverCount;
    @PositiveOrZero(message = "计费月份不能为负数")
    private Integer serviceMonths;
    @PositiveOrZero(message = "运营天数不能为负数")
    private Integer operatingDays;
    @PositiveOrZero(message = "单位能耗不能为负数")
    private BigDecimal unitConsumption;
    @PositiveOrZero(message = "年收入不能为负数")
    private BigDecimal annualIncome;
    @PositiveOrZero(message = "历史收入不能为负数")
    private BigDecimal historyIncome;
    @PositiveOrZero(message = "审批金额不能为负数")
    private BigDecimal approvedAmount;

    private String pricingBasisType;
    private String pricingBasisDesc;

    /** 1=是，0=否；空表示未知。 */
    private Integer authoritativeRef;
    /** 1=已取得且相符，0=缺失/不符；空表示未知。 */
    private Integer specialApprovalStatus;

    private String approvalRef;
    private String calcNote;
}
