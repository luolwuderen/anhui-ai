package cn.com.css.biz.workflow.trigger;

import java.util.Map;

/**
 * 工作流运行进入终态（成功、部分成功、失败、取消、超时、重启中断）时发布，
 * 用于把编排执行结果回写触发方（如任务执行轮次）。
 *
 * @param runId      工作流运行 ID
 * @param workflowId 流程 ID
 * @param bizType    业务绑定类型，为空表示纯试运行
 * @param bizId      业务绑定主键
 * @param status     终态：SUCCESS / PARTIAL / FAILED / CANCELLED / INTERRUPTED
 * @param error      失败原因，成功时为空
 * @param output     流程输出，节点约定字段可用于回写业务结果
 */
public record WorkflowRunFinishedEvent(Long runId, Long workflowId, String bizType, Long bizId,
                                       String status, String error, Map<String, Object> output) {
}
