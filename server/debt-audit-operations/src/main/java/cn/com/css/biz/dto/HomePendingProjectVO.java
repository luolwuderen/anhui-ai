package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 首页待审核项目明细。
 */
@Data
public class HomePendingProjectVO {

    private String projectCode;
    private String projectName;
    private String region;
    private String unit;
    private String batch;
    private BigDecimal applyAmount;
    private LocalDateTime createTime;
}
