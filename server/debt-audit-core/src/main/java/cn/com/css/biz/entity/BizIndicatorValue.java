package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("biz_indicator_value")
public class BizIndicatorValue {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long runId;
    private Long projectId;
    private String projectCode;
    private String projectName;
    private Long indicatorId;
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
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
