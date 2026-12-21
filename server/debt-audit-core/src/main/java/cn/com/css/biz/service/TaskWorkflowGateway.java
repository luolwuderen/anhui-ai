package cn.com.css.biz.service;

import java.util.Map;

/**
 * 任务触发工作流的端口：任务执行侧只依赖该接口，编排实现由运营模块提供，
 * 避免核心模块反向依赖编排模块形成循环。
 *
 * <p>未装配实现时，绑定工作流的任务不可执行，执行记录如实落为中断并写明原因；
 * 未绑定工作流的任务仍走内置执行器，保持既有行为。
 */
public interface TaskWorkflowGateway {

    /** 工作流引擎标识，用于回写执行轮次的执行引擎字段。 */
    String ENGINE = "WORKFLOW";

    /** 业务绑定类型：任务执行明细（一个项目一次流程运行，终态按项目回写结论）。 */
    String BIZ_TYPE_TASK_RUN_PROJECT = "TASK_RUN_PROJECT";

    /**
     * 校验流程当前是否可执行。
     *
     * @return null 表示可执行；否则返回不可用原因
     */
    String checkRunnable(Long workflowId);

    /**
     * 异步提交一次流程运行，立即返回运行编号，执行在编排线程池内完成。
     *
     * @param workflowId 流程 ID
     * @param input      流程入参（任务、轮次、项目等）
     * @param bizType    业务绑定类型，终态按该类型回写业务对象
     * @param bizId      业务绑定主键（如任务执行明细 ID）
     * @return 工作流运行编号
     */
    Long submit(Long workflowId, Map<String, Object> input, String bizType, Long bizId);

    /** 取消流程运行：任务终止时同步中断编排执行。 */
    void cancel(Long workflowRunId);
}
