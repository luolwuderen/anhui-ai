package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ProjectBudgetSaveRequest {

    private Long id;

    @NotBlank(message = "预算年度不能为空")
    @Pattern(regexp = "\\d{4}(?:[-/]\\d{4})?", message = "预算年度格式不正确，示例：2026 或 2026-2027")
    private String budgetYear;

    @PositiveOrZero(message = "运营收入不能为负数")
    private BigDecimal operatingIncome;
    @PositiveOrZero(message = "运营成本不能为负数")
    private BigDecimal operatingCost;
    @PositiveOrZero(message = "债券融资不能为负数")
    private BigDecimal bondFinancingAmount;
    @PositiveOrZero(message = "市场化融资不能为负数")
    private BigDecimal marketFinancingAmount;
    @PositiveOrZero(message = "债券还本不能为负数")
    private BigDecimal bondRepayAmount;
    @PositiveOrZero(message = "债券利息不能为负数")
    private BigDecimal bondInterestAmount;
    @PositiveOrZero(message = "市场化融资本息偿还不能为负数")
    private BigDecimal marketRepayAmount;
    private BigDecimal cumulativeBalance;
    @PositiveOrZero(message = "覆盖倍数不能为负数")
    private BigDecimal coverageRatio;
    private String remark;
}
