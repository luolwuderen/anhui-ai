package cn.com.css.system.dto;

import lombok.Data;

import java.time.LocalDate;

/**
 * 按自然日聚合的原始计数，服务层补齐缺失日期后转为柱状图数据。
 */
@Data
public class WorkbenchDayCountVO {

    private LocalDate day;
    private long num;
    private long extra;
}
