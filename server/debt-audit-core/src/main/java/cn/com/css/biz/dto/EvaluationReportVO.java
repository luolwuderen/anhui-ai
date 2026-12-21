package cn.com.css.biz.dto;

import cn.com.css.biz.entity.BizIndicatorEval;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
public class EvaluationReportVO {

    private String batchNo;
    private int indicatorCount;
    private BigDecimal accuracy;
    private BigDecimal missRate;
    private LocalDateTime evalTime;
    private List<BizIndicatorEval> records = new ArrayList<>();
}
