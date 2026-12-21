package cn.com.css.system.dto;

import lombok.Data;

/**
 * 资源占用指标：value 为展示值，percent 为条形宽度，tone 取 safe / warn / err。
 */
@Data
public class WorkbenchMetricVO {

    private String name;
    private String value;
    private int percent;
    private String tone;
    private String hint;
}
