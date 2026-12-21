package cn.com.css.system.dto;

import lombok.Data;

/**
 * 工作台横向占比条：percent 为相对最大值的百分比，用于条形宽度。
 */
@Data
public class WorkbenchKVVO {

    private String name;
    private long num;
    private int percent;
    private String note;
}
