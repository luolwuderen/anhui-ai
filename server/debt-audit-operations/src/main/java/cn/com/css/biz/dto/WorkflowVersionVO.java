package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 工作流发布版本：版本号、发布说明与快照时间。
 */
@Data
public class WorkflowVersionVO {

    private Long id;
    private Integer versionNo;
    private String operator;
    private String remark;
    private LocalDateTime createTime;
    /** 是否为当前已发布版本 */
    private boolean current;
}
