package cn.com.css.system.dto;

import lombok.Data;

/**
 * 工作台柱状图单日数据：num 为主口径，extra 为对比口径（如失败数）。
 */
@Data
public class WorkbenchBarVO {

    private String label;
    private long num;
    private long extra;
}
