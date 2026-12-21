package cn.com.css.biz.workflow.trigger;

import cn.com.css.biz.dto.WorkflowRunVO;
import cn.com.css.biz.entity.BizWorkflow;
import cn.com.css.biz.mapper.BizWorkflowMapper;
import cn.com.css.biz.service.TaskWorkflowGateway;
import cn.com.css.biz.service.WorkflowService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 任务触发工作流的实现：校验流程已启用后异步提交，业务绑定为任务执行轮次，
 * 终态由 {@link WorkflowRunFinishedEvent} 回写给 {@link TaskRunWorkflowListener}。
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

    @Override
    public String checkRunnable(Long workflowId) {
        BizWorkflow workflow = workflowId == null ? null : workflowMapper.selectById(workflowId);
        if (workflow == null) {
            return "绑定的执行流程不存在，请重新选择";
        }
        if (!BizWorkflow.STATUS_ENABLED.equals(workflow.getStatus())) {
            return "执行流程「" + workflow.getName() + "」未启用，请先在编排页面启用后再绑定";
        }
        return null;
    }

    @Override
    public Long submit(Long workflowId, Map<String, Object> input, String bizType, Long bizId) {
        WorkflowRunVO run = workflowService.submitRun(workflowId, input, TRIGGER_SYSTEM, bizType, bizId);
        return run.getId();
    }

    @Override
    public void cancel(Long workflowRunId) {
        workflowService.cancelRun(workflowRunId);
    }
}
