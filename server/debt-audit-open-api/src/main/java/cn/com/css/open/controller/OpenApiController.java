package cn.com.css.open.controller;

import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.api.Result;
import cn.com.css.open.dto.OpenDictItemVO;
import cn.com.css.open.dto.OpenIndicatorVO;
import cn.com.css.open.dto.OpenProjectVO;
import cn.com.css.open.dto.OpenReportVO;
import cn.com.css.open.dto.OpenTaskCreateRequest;
import cn.com.css.open.dto.OpenTaskCreateVO;
import cn.com.css.open.dto.OpenTaskStatusVO;
import cn.com.css.open.dto.OpenTokenRequest;
import cn.com.css.open.dto.OpenTokenVO;
import cn.com.css.open.entity.SysOpenApp;
import cn.com.css.open.filter.OpenApiAuthFilter;
import cn.com.css.open.service.OpenApiAuthService;
import cn.com.css.open.service.OpenApiService;
import cn.com.css.open.excepiton.OpenApiUnauthorizedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 对外开放接口（T11-13）：以只读查询为主，另提供创建审核任务（草稿）能力。
 *
 * <p>调用方式：先用 AppKey/AppSecret 调用 {@code POST /api/open/v1/auth/token} 换取短期令牌，
 * 之后在请求头携带 {@code Authorization: Bearer <access_token>}。
 * 数据范围由应用绑定租户决定，跨租户数据一律不可见；超限返回 429 与 Retry-After。
 */
@Tag(name = "开放接口", description = "第三方系统按 AppKey/AppSecret 换取令牌后调用，数据范围限定应用绑定租户")
@RestController
@RequestMapping("/api/open/v1")
@RequiredArgsConstructor
public class OpenApiController {

    private final OpenApiAuthService authService;
    private final OpenApiService openApiService;

    @Operation(summary = "换取访问令牌", description = "client_credentials 式：应用凭据换短期 access_token，失败统一返回 401")
    @PostMapping("/auth/token")
    public ResponseEntity<Result<OpenTokenVO>> token(@Valid @RequestBody OpenTokenRequest request) {
        try {
            return ResponseEntity.ok(Result.ok(authService.issueToken(request)));
        } catch (OpenApiUnauthorizedException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Result.fail(401, "应用凭据无效或应用已停用"));
        }
    }

    @Operation(summary = "项目列表", description = "按当前应用绑定租户分页查询项目基础信息")
    @SecurityRequirement(name = "openApiToken")
    @GetMapping("/projects")
    public Result<PageResult<OpenProjectVO>> projects(PageQuery query,
                                                     @RequestParam(required = false) String keyword,
                                                     @RequestParam(required = false) String region,
                                                     @RequestParam(required = false) String batch) {
        return Result.ok(openApiService.projects(query, keyword, region, batch));
    }

    @Operation(summary = "项目详情", description = "返回项目基础信息，不含文件与审批明细")
    @SecurityRequirement(name = "openApiToken")
    @GetMapping("/projects/{id}")
    public Result<OpenProjectVO> project(@PathVariable Long id) {
        return Result.ok(openApiService.project(id));
    }

    @Operation(summary = "项目指标值", description = "返回该项目最近一轮执行提取的指标值，未提取到带缺失原因")
    @SecurityRequirement(name = "openApiToken")
    @GetMapping("/projects/{projectId}/indicators")
    public Result<List<OpenIndicatorVO>> indicators(@PathVariable Long projectId) {
        return Result.ok(openApiService.indicators(projectId));
    }

    @Operation(summary = "任务执行状态", description = "返回任务发布 / 执行状态与最近一轮执行统计")
    @SecurityRequirement(name = "openApiToken")
    @GetMapping("/tasks/{id}/status")
    public Result<OpenTaskStatusVO> taskStatus(@PathVariable Long id) {
        return Result.ok(openApiService.taskStatus(id));
    }

    @Operation(summary = "报告结论摘要", description = "返回报告状态、结论与风险等级，不返回报告正文")
    @SecurityRequirement(name = "openApiToken")
    @GetMapping("/reports/{id}")
    public Result<OpenReportVO> report(@PathVariable Long id) {
        return Result.ok(openApiService.report(id));
    }

    @Operation(summary = "字典查询", description = "按字典类型编码查询启用字典项，租户未维护时回落平台默认")
    @SecurityRequirement(name = "openApiToken")
    @GetMapping("/dicts/{typeCode}")
    public Result<List<OpenDictItemVO>> dicts(@PathVariable String typeCode) {
        return Result.ok(openApiService.dictItems(typeCode));
    }

    @Operation(summary = "创建审核任务", description = "落为草稿任务并绑定项目，requestId 为幂等键，重复提交返回首次结果")
    @SecurityRequirement(name = "openApiToken")
    @PostMapping("/audit-tasks")
    public Result<OpenTaskCreateVO> createAuditTask(@Valid @RequestBody OpenTaskCreateRequest request,
                                                    @Parameter(hidden = true)
                                                    @RequestAttribute(OpenApiAuthFilter.APP_ATTRIBUTE) SysOpenApp app) {
        return Result.ok(openApiService.createAuditTask(app.getAppKey(), request));
    }
}
