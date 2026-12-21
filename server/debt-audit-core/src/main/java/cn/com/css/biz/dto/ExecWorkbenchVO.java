package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

/**
 * 执行工作台 · 任务信息与项目清单。
 */
@Data
public class ExecWorkbenchVO {

    private Long taskId;
    private String name;
    private String batch;
    private String execMode;
    private String publishStatus;
    private String execStatus;
    private String execRound;
    private Integer projectCount;
    private Integer roundNo;
    private Long runId;
    private String runStatus;
    /** 执行引擎：WORKFLOW 绑定工作流 / BUILTIN 内置执行器 */
    private String engine;
    /** 工作流运行编号，仅工作流引擎有值 */
    private Long workflowRunId;
    /** 本轮失败原因，成功时为空 */
    private String errorMessage;
    private List<ExecProjectVO> rows;
}
