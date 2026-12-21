package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 工作流最近运行信息：列表展示「最近运行」列。
 */
@Data
public class WorkflowLastRunVO {

    private Long workflowId;
    private LocalDateTime lastRunTime;
    private Integer runCount;
}
