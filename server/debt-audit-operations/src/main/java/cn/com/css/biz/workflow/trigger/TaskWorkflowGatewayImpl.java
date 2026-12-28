package cn.com.css.biz.workflow.trigger;

import cn.com.css.biz.entity.BizWorkflow;
import cn.com.css.biz.mapper.BizWorkflowDifyRunMapper;
import cn.com.css.biz.mapper.BizWorkflowMapper;
import cn.com.css.biz.service.DifyWorkflowService;
import cn.com.css.biz.service.TaskWorkflowGateway;
import cn.com.css.biz.service.WorkflowDifyBindingService;
import cn.com.css.biz.service.WorkflowService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 任务触发工作流的实现：校验流程已启用后异步提交，业务绑定为任务执行轮次，
 * 终态由 {@link WorkflowRunFinishedEvent} 回写给 {@link TaskRunWorkflowListener}。
 *
 * <p>DIFY 引擎直接提交 Dify Workflow，运行记录落在 {@code biz_workflow_dify_run}；
 * LOCAL 引擎继续走本地 DAG/步骤引擎和 {@code biz_workflow_run}。
 */
@Component
@RequiredArgsConstructor
public class TaskWorkflowGatewayImpl implements TaskWorkflowGateway {

    /** 业务绑定类型：任务执行明细（按项目逐个提交），取自端口常量 */
    public static final String BIZ_TYPE_TASK_RUN_PROJECT = TaskWorkflowGateway.BIZ_TYPE_TASK_RUN_PROJECT;
    /** 触发类型：任务/系统触发（字典 workflow_trigger_type） */
    public static final String TRIGGER_SYSTEM = "SYSTEM";

    private final WorkflowService workflowService;
    private final BizWorkflowMapper workflowMapper;
    private final WorkflowDifyBindingService difyBindingService;
    private final DifyWorkflowService difyWorkflowService;
    private final BizWorkflowDifyRunMapper difyRunMapper;

    @Override
    public String checkRunnable(Long workflowId) {
        BizWorkflow workflow = workflowId == null ? null : workflowMapper.selectById(workflowId);
        if (workflow == null) {
            return "绑定的执行流程不存在，请重新选择";
        }
        if (!BizWorkflow.STATUS_ENABLED.equals(workflow.getStatus())) {
            return "执行流程「" + workflow.getName() + "」未启用，请先在编排页面启用后再绑定";
        }
        if (isDify(workflow)) {
            try {
                WorkflowDifyBindingService.ResolvedCredential credential =
                        difyBindingService.resolveCredential(workflow);
                if (credential == null || credential.appId() == null || credential.apiKey() == null) {
                    return "Dify 流程绑定或应用 Key 不完整，请重新绑定后再执行";
                }
            } catch (RuntimeException e) {
                return e.getMessage();
            }
        }
        return null;
    }

    @Override
    public Long submit(Long workflowId, Map<String, Object> input, String bizType, Long bizId) {
        BizWorkflow workflow = workflowMapper.selectById(workflowId);
        if (workflow != null && isDify(workflow)) {
            return difyWorkflowService.submitTaskRun(workflowId, input, bizType, bizId);
        }
        return workflowService.submitRun(workflowId, input, TRIGGER_SYSTEM, bizType, bizId).getId();
    }

    @Override
    public void cancel(Long workflowRunId) {
        // DIFY 桥接返回的是 biz_workflow_dify_run 主键。当前 Dify 阻塞工作流通常很快结束，
        // 无远程 stop 接口时不调用本地引擎取消，避免把 Dify 运行 ID 误传给本地运行表。
        if (workflowRunId != null && difyRunMapper.selectById(workflowRunId) != null) {
            return;
        }
        workflowService.cancelRun(workflowRunId);
    }

    private boolean isDify(BizWorkflow workflow) {
        return BizWorkflow.ENGINE_DIFY.equalsIgnoreCase(workflow.getEngineType());
    }
}
