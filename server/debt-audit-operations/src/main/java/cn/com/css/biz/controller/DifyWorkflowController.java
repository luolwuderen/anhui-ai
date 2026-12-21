package cn.com.css.biz.controller;

import cn.com.css.biz.dto.DifyConfigVO;
import cn.com.css.biz.dto.DifyConnectivityVO;
import cn.com.css.biz.dto.DifyRunRequest;
import cn.com.css.biz.dto.DifyRunVO;
import cn.com.css.biz.service.DifyWorkflowService;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Dify 工作流编排接入：配置下发、连通性探测、试运行与运行记录。
 * 编排界面由 Dify 提供，本控制器只做配置下发与运行透传落库。
 */
@RestController
@RequestMapping("/api/dify")
@RequiredArgsConstructor
public class DifyWorkflowController {

    private final DifyWorkflowService difyWorkflowService;

    /** 编排页配置：嵌入地址、是否可用与降级提示。 */
    @GetMapping("/config")
    @PreAuthorize("hasAuthority('workflow:design')")
    public Result<DifyConfigVO> config() {
        return Result.ok(difyWorkflowService.config());
    }

    /** 连通性探测：验证 API 地址、应用ID 与密钥是否可用。 */
    @PostMapping("/connectivity")
    @PreAuthorize("hasAuthority('workflow:design')")
    public Result<DifyConnectivityVO> connectivity() {
        return Result.ok(difyWorkflowService.connectivity());
    }

    /** 试运行：透传 Dify 工作流运行接口，结果落库。 */
    @PostMapping("/runs")
    @AuditLog(module = "工作流编排", action = "Dify 试运行")
    @PreAuthorize("hasAuthority('workflow:run')")
    public Result<DifyRunVO> run(@RequestBody(required = false) DifyRunRequest request) {
        return Result.ok(difyWorkflowService.run(request));
    }

    @GetMapping("/runs")
    @PreAuthorize("hasAuthority('workflow:run')")
    public Result<List<DifyRunVO>> runs(@RequestParam(required = false) Long workflowId,
                                        @RequestParam(required = false) Integer limit) {
        return Result.ok(difyWorkflowService.runs(workflowId, limit));
    }

    @GetMapping("/runs/{id}")
    @PreAuthorize("hasAuthority('workflow:run')")
    public Result<DifyRunVO> detail(@PathVariable Long id) {
        return Result.ok(difyWorkflowService.detail(id));
    }
}
