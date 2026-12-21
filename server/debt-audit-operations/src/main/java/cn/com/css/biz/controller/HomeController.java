package cn.com.css.biz.controller;

import cn.com.css.biz.dto.HomeBatchStatVO;
import cn.com.css.biz.dto.HomeOverviewVO;
import cn.com.css.biz.dto.HomePendingProjectVO;
import cn.com.css.biz.dto.HomeTaskCoverageVO;
import cn.com.css.biz.service.HomeService;
import cn.com.css.common.api.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 首页业务工作台。首页是登录后的统一入口，仅要求已登录，指标与待办按数据范围收敛。
 */
@RestController
@RequestMapping("/api/home")
@RequiredArgsConstructor
public class HomeController {

    private final HomeService homeService;

    @GetMapping("/overview")
    public Result<HomeOverviewVO> overview() {
        return Result.ok(homeService.overview());
    }

    @GetMapping("/pending-projects")
    public Result<List<HomePendingProjectVO>> pendingProjects() {
        return Result.ok(homeService.pendingProjects());
    }

    @GetMapping("/batch-stats")
    public Result<List<HomeBatchStatVO>> batchStats() {
        return Result.ok(homeService.batchStats());
    }

    @GetMapping("/task-coverage")
    public Result<List<HomeTaskCoverageVO>> taskCoverage() {
        return Result.ok(homeService.taskCoverage());
    }
}
