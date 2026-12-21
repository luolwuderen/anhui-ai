package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 分行业收入定价、使用率、历史均值等基准数据；数值为空表示尚未采集，不得作为判定基准。 */
@Data
@TableName("biz_revenue_benchmark")
public class BizRevenueBenchmark {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String incomeType;
    private String dimensionCode;
    private String regionCode;
    private String regionName;
    private String priceUnit;
    private BigDecimal priceUpperLimit;
    private BigDecimal baseFee;
    private BigDecimal ratePerUnit;
    private BigDecimal rateUpperLimit;
    private BigDecimal quantityUpperLimit;
    private BigDecimal monthsMax;
    private BigDecimal growthLimit;
    private BigDecimal historicalAvgIncome;
    private BigDecimal incomeUpperLimit;
    private String sourceName;
    private String sourceUrl;
    private LocalDate effectiveDate;
    private String status;
    private String remark;
    private Long tenantId;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
