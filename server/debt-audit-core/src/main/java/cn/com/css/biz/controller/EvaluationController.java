package cn.com.css.biz.controller;

import cn.com.css.biz.dto.EvaluationReportVO;
import cn.com.css.biz.service.EvaluationService;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/indicator/evaluations")
@RequiredArgsConstructor
public class EvaluationController {

    private final EvaluationService evaluationService;

    @GetMapping("/report")
    @PreAuthorize("hasAuthority('indicator:list')")
    public Result<EvaluationReportVO> report(@RequestParam(required = false) String batchNo) {
        return Result.ok(evaluationService.report(batchNo));
    }

    @PostMapping("/run")
    @AuditLog(module = "指标评测", action = "执行指标评测")
    @PreAuthorize("hasAuthority('indicator:update')")
    public Result<EvaluationReportVO> run() {
        return Result.ok(evaluationService.run());
    }
}
