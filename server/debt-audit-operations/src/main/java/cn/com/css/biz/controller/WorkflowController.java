package cn.com.css.biz.controller;

import cn.com.css.biz.dto.WorkflowDebugNodeRequest;
import cn.com.css.biz.dto.WorkflowDebugResumeRequest;
import cn.com.css.biz.dto.WorkflowDebugRunRequest;
import cn.com.css.biz.dto.WorkflowDifyAppVO;
import cn.com.css.biz.dto.WorkflowDifyBindRequest;
import cn.com.css.biz.dto.WorkflowDifyBindingVO;
import cn.com.css.biz.dto.WorkflowModeRequest;
import cn.com.css.biz.dto.WorkflowBindableVO;
import cn.com.css.biz.dto.WorkflowNodeLogVO;
import cn.com.css.biz.dto.WorkflowNodeSpecVO;
import cn.com.css.biz.dto.WorkflowRunRequest;
import cn.com.css.biz.dto.WorkflowRunVO;
import cn.com.css.biz.dto.WorkflowSaveRequest;
import cn.com.css.biz.dto.WorkflowStepDetailVO;
import cn.com.css.biz.dto.WorkflowStepSaveRequest;
import cn.com.css.biz.dto.WorkflowVO;
import cn.com.css.biz.dto.WorkflowVersionVO;
import cn.com.css.biz.service.WorkflowDesignService;
import cn.com.css.biz.service.WorkflowDifyBindingService;
import cn.com.css.biz.service.WorkflowService;
import cn.com.css.biz.workflow.dsl.WorkflowValidation;
import cn.com.css.biz.workflow.engine.NodeDebugResult;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 工作流编排：DSL 校验、保存、启用/停用与试运行。
 */
@RestController
@RequestMapping("/api/workflows")
@RequiredArgsConstructor
public class WorkflowController {

    private final WorkflowService workflowService;
    private final WorkflowDesignService designService;
    private final WorkflowDifyBindingService difyBindingService;

    @GetMapping
    @PreAuthorize("hasAuthority('workflow:design')")
    public Result<List<WorkflowVO>> list() {
        return Result.ok(workflowService.list());
    }

    /**
     * 任务配置可选执行流程：与「工作流应用」页面保持一致，返回已接入的 Dify 流程，
     * 以及尚未接入的应用；includeId 用于回显已绑定但应用已删除的流程。
     */
    @GetMapping("/bindable")
    @PreAuthorize("hasAnyAuthority('workflow:design', 'task:create', 'task:update')")
    public Result<WorkflowBindableVO> bindable(@RequestParam(required = false) Long includeId) {
        return Result.ok(workflowService.executionOptions(includeId));
    }

    /** 把「工作流应用」页面创建的应用接入本地流程台账，供任务绑定执行。 */
    @PostMapping("/dify/adopt")
    @AuditLog(module = "工作流编排", action = "接入工作流应用")
    @PreAuthorize("hasAnyAuthority('workflow:save', 'task:create', 'task:update')")
    public Result<WorkflowVO> adoptDifyApp(@RequestBody WorkflowDifyBindRequest request) {
        return Result.ok(difyBindingService.adopt(request == null ? null : request.getAppId()));
    }

    /** 节点目录：步骤编排的节点面板数据来源。 */
    @GetMapping("/nodes")
    @PreAuthorize("hasAuthority('workflow:design')")
    public Result<List<WorkflowNodeSpecVO>> nodeCatalog() {
        return Result.ok(designService.nodeCatalog());
    }

    @GetMapping("/{id}/steps")
    @PreAuthorize("hasAuthority('workflow:design')")
    public Result<WorkflowStepDetailVO> steps(@PathVariable Long id) {
        return Result.ok(designService.steps(id));
    }

    /** 由当前图形定义生成步骤草案，不落库；返回忽略的节点等提示。 */
    @GetMapping("/{id}/steps/convert")
    @PreAuthorize("hasAuthority('workflow:design')")
    public Result<WorkflowStepDetailVO> convertSteps(@PathVariable Long id) {
        return Result.ok(designService.convert(id));
    }

    @PutMapping("/{id}/steps")
    @AuditLog(module = "工作流编排", action = "保存步骤编排")
    @PreAuthorize("hasAuthority('workflow:save')")
    public Result<WorkflowStepDetailVO> saveSteps(@PathVariable Long id,
                                                  @RequestBody WorkflowStepSaveRequest request) {
        return Result.ok(designService.saveSteps(id, request));
    }

    @PutMapping("/{id}/mode")
    @AuditLog(module = "工作流编排", action = "切换编排模式")
    @PreAuthorize("hasAuthority('workflow:save')")
    public Result<WorkflowVO> switchMode(@PathVariable Long id, @RequestBody WorkflowModeRequest request) {
        return Result.ok(designService.switchMode(id, request == null ? null : request.getMode()));
    }

    @GetMapping("/{id}/versions")
    @PreAuthorize("hasAuthority('workflow:design')")
    public Result<List<WorkflowVersionVO>> versions(@PathVariable Long id) {
        return Result.ok(designService.versions(id));
    }

    @PostMapping("/{id}/rollback/{versionNo}")
    @AuditLog(module = "工作流编排", action = "回滚流程版本")
    @PreAuthorize("hasAuthority('workflow:publish')")
    public Result<WorkflowVO> rollback(@PathVariable Long id, @PathVariable Integer versionNo) {
        return Result.ok(designService.rollback(id, versionNo));
    }

    /** 节点执行轨迹：按运行编号返回逐步骤状态、输入输出摘要与耗时。 */
    @GetMapping("/runs/{runId}/node-logs")
    @PreAuthorize("hasAuthority('workflow:run')")
    public Result<List<WorkflowNodeLogVO>> nodeLogs(@PathVariable Long runId) {
        return Result.ok(designService.nodeLogs(runId));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('workflow:design')")
    public Result<WorkflowVO> detail(@PathVariable Long id) {
        WorkflowVO detail = workflowService.detail(id);
        WorkflowDifyBindingVO binding = difyBindingService.getBinding(id);
        detail.setDifyAppId(binding.getAppId());
        detail.setDifyEmbedUrl(binding.getEmbedUrl());
        detail.setDifyReady(binding.getReady());
        if (binding.getEngineType() != null) {
            detail.setEngineType(binding.getEngineType());
        }
        return Result.ok(detail);
    }

    /** 查询流程与独立 Dify 应用的绑定和嵌入地址（不返回密钥）。 */
    @GetMapping("/{id}/dify-binding")
    @PreAuthorize("hasAuthority('workflow:design')")
    public Result<WorkflowDifyBindingVO> difyBinding(@PathVariable Long id) {
        return Result.ok(difyBindingService.getBinding(id));
    }

    /** Dify 控制台已有的工作流应用清单：供「从工作流应用选择」直接绑定，不返回任何密钥。 */
    @GetMapping("/dify/apps")
    @PreAuthorize("hasAuthority('workflow:design')")
    public Result<List<WorkflowDifyAppVO>> difyApps() {
        return Result.ok(difyBindingService.listDifyApps());
    }

    /** 自动创建或绑定独立 Dify Workflow App，并保存该应用的 Service API Key。 */
    @PostMapping("/{id}/dify/bind")
    @AuditLog(module = "工作流编排", action = "绑定 Dify 应用")
    @PreAuthorize("hasAuthority('workflow:save')")
    public Result<WorkflowDifyBindingVO> bindDify(@PathVariable Long id,
                                                   @RequestBody(required = false) WorkflowDifyBindRequest request) {
        return Result.ok(difyBindingService.bind(id, request));
    }

    @PostMapping("/validate")
    @PreAuthorize("hasAuthority('workflow:design')")
    public Result<WorkflowValidation> validate(@RequestBody WorkflowSaveRequest request) {
        return Result.ok(workflowService.validate(null, request));
    }

    @GetMapping("/{id}/validate")
    @PreAuthorize("hasAuthority('workflow:design')")
    public Result<WorkflowValidation> validateSaved(@PathVariable Long id) {
        return Result.ok(workflowService.validate(id, null));
    }

    @PostMapping
    @AuditLog(module = "工作流编排", action = "新建流程")
    @PreAuthorize("hasAuthority('workflow:save')")
    public Result<WorkflowVO> create(@RequestBody WorkflowSaveRequest request) {
        return Result.ok(workflowService.create(request));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "工作流编排", action = "保存流程")
    @PreAuthorize("hasAuthority('workflow:save')")
    public Result<WorkflowVO> save(@PathVariable Long id, @RequestBody WorkflowSaveRequest request) {
        return Result.ok(workflowService.save(id, request));
    }

    @PostMapping("/{id}/publish")
    @AuditLog(module = "工作流编排", action = "启用流程")
    @PreAuthorize("hasAuthority('workflow:publish')")
    public Result<WorkflowVO> publish(@PathVariable Long id) {
        return Result.ok(workflowService.publish(id));
    }

    @PostMapping("/{id}/disable")
    @AuditLog(module = "工作流编排", action = "停用流程")
    @PreAuthorize("hasAuthority('workflow:publish')")
    public Result<WorkflowVO> disable(@PathVariable Long id) {
        return Result.ok(workflowService.disable(id));
    }

    @PostMapping("/{id}/run")
    @AuditLog(module = "工作流编排", action = "试运行流程")
    @PreAuthorize("hasAuthority('workflow:run')")
    public Result<WorkflowRunVO> run(@PathVariable Long id, @RequestBody(required = false) WorkflowRunRequest request) {
        return Result.ok(workflowService.run(id, request));
    }

    @PostMapping("/{id}/run/async")
    @AuditLog(module = "工作流编排", action = "异步试运行流程")
    @PreAuthorize("hasAuthority('workflow:run')")
    public Result<WorkflowRunVO> runAsync(@PathVariable Long id,
                                          @RequestBody(required = false) WorkflowRunRequest request) {
        return Result.ok(workflowService.submitRun(id, request));
    }

    @GetMapping("/runs/{runId}")
    @PreAuthorize("hasAuthority('workflow:run')")
    public Result<WorkflowRunVO> runDetail(@PathVariable Long runId) {
        return Result.ok(workflowService.getRun(runId));
    }

    @PostMapping("/runs/{runId}/cancel")
    @AuditLog(module = "工作流编排", action = "取消流程执行")
    @PreAuthorize("hasAuthority('workflow:run')")
    public Result<WorkflowRunVO> cancelRun(@PathVariable Long runId) {
        return Result.ok(workflowService.cancelRun(runId));
    }

    @GetMapping("/{id}/runs")
    @PreAuthorize("hasAuthority('workflow:design')")
    public Result<List<WorkflowRunVO>> runs(@PathVariable Long id) {
        return Result.ok(workflowService.runs(id));
    }

    @PostMapping("/{id}/debug/node")
    @AuditLog(module = "工作流调试", action = "单节点调试")
    @PreAuthorize("hasAuthority('workflow:run')")
    public Result<NodeDebugResult> debugNode(@PathVariable Long id,
                                             @RequestBody WorkflowDebugNodeRequest request) {
        return Result.ok(workflowService.debugNode(id, request));
    }

    @PostMapping("/{id}/debug/run")
    @AuditLog(module = "工作流调试", action = "断点调试")
    @PreAuthorize("hasAuthority('workflow:run')")
    public Result<WorkflowRunVO> debugRun(@PathVariable Long id,
                                          @RequestBody(required = false) WorkflowDebugRunRequest request) {
        return Result.ok(workflowService.debugRun(id, request));
    }

    @PostMapping("/{id}/debug/resume")
    @AuditLog(module = "工作流调试", action = "继续调试")
    @PreAuthorize("hasAuthority('workflow:run')")
    public Result<WorkflowRunVO> debugResume(@PathVariable Long id,
                                             @RequestBody WorkflowDebugResumeRequest request) {
        return Result.ok(workflowService.debugResume(id, request));
    }
}
