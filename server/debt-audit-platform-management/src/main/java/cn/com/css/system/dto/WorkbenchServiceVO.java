package cn.com.css.system.dto;

import lombok.Data;

/**
 * 系统服务状态：status 取 ok / warn / err，均为运行时实测结果。
 */
@Data
public class WorkbenchServiceVO {

    private String name;
    private String detail;
    private String status;
}
