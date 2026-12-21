package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 项目收支预算表明细（按年度）。金额单位统一为万元。
 * E/F/I/K 列口径以项目提供的收支预算表模板为准：债券/市场化融资及对应偿还列。
 */
@Data
@TableName("biz_project_budget")
public class BizProjectBudget {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long projectId;
    private String budgetYear;
    private BigDecimal operatingIncome;
    private BigDecimal operatingCost;
    private BigDecimal bondFinancingAmount;
    private BigDecimal marketFinancingAmount;
    private BigDecimal bondRepayAmount;
    private BigDecimal bondInterestAmount;
    private BigDecimal marketRepayAmount;
    private BigDecimal cumulativeBalance;
    private BigDecimal coverageRatio;
    private String remark;
    private Long tenantId;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
