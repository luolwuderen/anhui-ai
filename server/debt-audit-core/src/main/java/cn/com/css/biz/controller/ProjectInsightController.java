package cn.com.css.biz.controller;

import cn.com.css.biz.dto.ProjectIndicatorVO;
import cn.com.css.biz.dto.ProjectKnowledgeVO;
import cn.com.css.biz.dto.ProjectRuleHitVO;
import cn.com.css.biz.service.ProjectInsightService;
import cn.com.css.common.api.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 执行工作台项目级洞察：查看规则命中、指标提取值、项目知识库片段。
 */
@RestController
@RequestMapping("/api/task-runs/tasks/{taskId}/projects/{projectId}")
@RequiredArgsConstructor
public class ProjectInsightController {

    private final ProjectInsightService projectInsightService;

    @GetMapping("/rule-hits")
    @PreAuthorize("hasAuthority('exec:list')")
    public Result<List<ProjectRuleHitVO>> ruleHits(@PathVariable Long taskId, @PathVariable Long projectId) {
        return Result.ok(projectInsightService.ruleHits(taskId, projectId));
    }

    @GetMapping("/indicators")
    @PreAuthorize("hasAuthority('exec:list')")
    public Result<List<ProjectIndicatorVO>> indicators(@PathVariable Long taskId, @PathVariable Long projectId) {
        return Result.ok(projectInsightService.indicators(projectId));
    }

    @GetMapping("/knowledge")
    @PreAuthorize("hasAuthority('exec:list')")
    public Result<ProjectKnowledgeVO> knowledge(@PathVariable Long taskId,
                                                @PathVariable Long projectId,
                                                @RequestParam(required = false) Integer topK) {
        return Result.ok(projectInsightService.knowledge(projectId, topK));
    }
}
