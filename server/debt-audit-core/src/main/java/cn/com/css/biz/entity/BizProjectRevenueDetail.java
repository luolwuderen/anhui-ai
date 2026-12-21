package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 项目分收入类型、分年度的测算因子与依据。金额单位以 price_unit/amount_unit 标注为准。 */
@Data
@TableName("biz_project_revenue_detail")
public class BizProjectRevenueDetail {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long projectId;
    private String incomeType;
    private String dimensionCode;
    private String incomeYear;
    private String priceUnit;
    private BigDecimal unitPrice;
    private BigDecimal quantity;
    private BigDecimal scaleAmount;
    private BigDecimal usageRate;
    private BigDecimal turnoverCount;
    private Integer serviceMonths;
    private Integer operatingDays;
    private BigDecimal unitConsumption;
    private BigDecimal annualIncome;
    private BigDecimal historyIncome;
    private BigDecimal approvedAmount;
    private String pricingBasisType;
    private String pricingBasisDesc;
    private Integer authoritativeRef;
    private Integer specialApprovalStatus;
    private String approvalRef;
    private String calcNote;
    private Long tenantId;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
