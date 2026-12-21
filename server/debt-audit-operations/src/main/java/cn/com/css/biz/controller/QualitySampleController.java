package cn.com.css.biz.controller;

import cn.com.css.biz.dto.QualitySampleStatsVO;
import cn.com.css.biz.dto.QualitySampleVO;
import cn.com.css.biz.dto.SampleOptionVO;
import cn.com.css.biz.dto.SaveQualitySampleRequest;
import cn.com.css.biz.service.QualitySampleService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/pilot/samples")
@RequiredArgsConstructor
public class QualitySampleController {

    private final QualitySampleService sampleService;

    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('sample:list')")
    public Result<QualitySampleStatsVO> stats(@RequestParam(required = false) Long batchId) {
        return Result.ok(sampleService.stats(batchId));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('sample:list')")
    public Result<PageResult<QualitySampleVO>> page(PageQuery query,
                                                    @RequestParam(required = false) Long batchId,
                                                    @RequestParam(required = false) String result,
                                                    @RequestParam(required = false) String keyword) {
        return Result.ok(sampleService.page(query, batchId, result, keyword));
    }

    @GetMapping("/options")
    @PreAuthorize("hasAuthority('sample:create')")
    public Result<List<SampleOptionVO>> options(@RequestParam Long batchId) {
        return Result.ok(sampleService.options(batchId));
    }

    @PostMapping
    @AuditLog(module = "质量抽检", action = "新增抽检结论")
    @PreAuthorize("hasAuthority('sample:create')")
    public Result<Long> create(@Valid @RequestBody SaveQualitySampleRequest request) {
        return Result.ok(sampleService.create(request));
    }
}
