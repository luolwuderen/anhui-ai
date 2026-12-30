package cn.com.css.biz.service;

import cn.com.css.biz.dto.WorkflowDebugNodeRequest;
import cn.com.css.biz.dto.WorkflowBindableVO;
import cn.com.css.biz.dto.WorkflowDebugResumeRequest;
import cn.com.css.biz.dto.WorkflowDebugRunRequest;
import cn.com.css.biz.dto.WorkflowRunRequest;
import cn.com.css.biz.dto.WorkflowRunVO;
import cn.com.css.biz.dto.WorkflowSaveRequest;
import cn.com.css.biz.dto.WorkflowVO;
import cn.com.css.biz.workflow.dsl.WorkflowValidation;
import cn.com.css.biz.workflow.engine.NodeDebugResult;

import java.util.List;
import java.util.Map;

/**
 * 工作流编排服务：DSL 校验、保存、启用/停用与试运行。
 */
public interface WorkflowService {

    List<WorkflowVO> list();

    /**
     * 任务可绑定的执行流程：只保留 Dify 引擎、且绑定的应用仍存在于「工作流应用」侧的流程，
     * 同时给出尚未接入本地台账的应用，供任务配置按需接入。
     *
     * @param includeId 当前任务已绑定的流程 ID；即使其应用已被删除也一并返回并标记 stale，
     *                  避免编辑历史任务时静默丢绑定
     */
    WorkflowBindableVO executionOptions(Long includeId);

    WorkflowVO detail(Long id);

    WorkflowValidation validate(Long id, WorkflowSaveRequest request);

    WorkflowVO create(WorkflowSaveRequest request);

    WorkflowVO save(Long id, WorkflowSaveRequest request);

    WorkflowVO publish(Long id);

    WorkflowVO disable(Long id);

    /**
     * 试运行：草稿与启用流程均可执行，执行结果与节点追踪落库。
     */
    WorkflowRunVO run(Long id, WorkflowRunRequest request);

    /**
     * 异步试运行：先落 RUNNING 记录并立即返回运行编号，执行在后台线程完成。
     *
     * <p>不加事务：运行记录必须先对其他线程可见，后台线程才能回写状态与追踪。
     * 整体超时由调度器看门狗控制，超时与取消都以「状态仍为 RUNNING」为回写前提，
     * 避免覆盖已完成的终态。
     */
    WorkflowRunVO submitRun(Long id, WorkflowRunRequest request);

    /**
     * 触发方提交运行：triggerType 由触发方给定（任务触发 SYSTEM / 定时触发 SCHEDULE），
     * bizType + bizId 绑定业务对象，运行进入终态后发布事件回写业务状态。
     */
    WorkflowRunVO submitRun(Long id, Map<String, Object> input, String triggerType,
        String bizType, Long bizId);

    WorkflowRunVO getRun(Long runId);

    /**
     * 取消异步执行：中断后台线程并落库为已取消；已结束的执行不可取消。
     */
    WorkflowRunVO cancelRun(Long runId);

    /**
     * 启动自愈：进程重启后遗留的 RUNNING 记录已无执行线程，统一置为已中断。
     * 跨租户扫描，避免只修复默认租户的残留记录。
     */
    void recoverInterruptedRuns();

    /**
     * 断点调试：按样例入参运行，命中断点时暂停并保存可恢复的调试状态。
     */
    WorkflowRunVO debugRun(Long id, WorkflowDebugRunRequest request);

    /**
     * 继续调试：从暂停快照恢复执行；当前断点在继续时自动跳过，避免原地重复暂停。
     */
    WorkflowRunVO debugResume(Long id, WorkflowDebugResumeRequest request);

    /**
     * 单节点调试：按模拟入参执行指定节点，返回节点输出与条件分支命中出线。
     */
    NodeDebugResult debugNode(Long id, WorkflowDebugNodeRequest request);

    List<WorkflowRunVO> runs(Long id);
}
