package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("biz_indicator_eval")
public class BizIndicatorEval {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String batchNo;
    private Long indicatorId;
    private String indicatorCode;
    private String indicatorName;
    private Integer sampleTotal;
    private Integer hitCount;
    private Integer missCount;
    private BigDecimal accuracy;
    private BigDecimal missRate;
    private LocalDateTime evalTime;
}
