package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.HomeBatchStatVO;
import cn.com.css.biz.dto.HomeOverviewVO;
import cn.com.css.biz.dto.HomePendingProjectVO;
import cn.com.css.biz.dto.HomeTaskCoverageVO;
import cn.com.css.biz.mapper.HomeMapper;
import cn.com.css.biz.service.HomeService;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link HomeService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class HomeServiceImpl implements HomeService {

    private static final int RECENT_RUN_LIMIT = 5;

    private final HomeMapper homeMapper;

    @Override
    public HomeOverviewVO overview() {
        LocalDateTime weekStart = LocalDate.now().with(DayOfWeek.MONDAY).atStartOfDay();
        int year = LocalDate.now().getYear();

        long pending = homeMapper.countPendingProjects();
        long total = homeMapper.countProjectsByYear(year);
        long included = homeMapper.countIncludedProjects();
        long unIncluded = Math.max(total - included, 0);

        HomeOverviewVO vo = new HomeOverviewVO();
        vo.setPendingProjectCount(pending);
        vo.setTotalProjectCount(total);
        vo.setIncludedProjectCount(Math.min(included, total));
        vo.setUnIncludedCount(unIncluded);
        vo.setCoverageRate(total == 0 ? 0 : (int) Math.round(included * 100.0 / total));
        vo.setPendingReviewCount(homeMapper.countReviewByStatus("PENDING"));
        vo.setDoingReviewCount(homeMapper.countReviewByStatus("DOING"));
        vo.setWeekNewPendingCount(homeMapper.countPendingProjectsSince(weekStart));
        vo.setWeekNewBatches(String.join("、", homeMapper.selectPendingBatchesSince(weekStart)));
        vo.setRecentRuns(homeMapper.selectRecentRuns(RECENT_RUN_LIMIT));
        return vo;
    }

    @Override
    public List<HomeBatchStatVO> batchStats() {
        Map<String, HomeBatchStatVO> merged = new LinkedHashMap<>();
        for (HomeBatchStatVO row : homeMapper.selectBatchStats(LocalDate.now().getYear())) {
            String batch = row.getBatch() == null ? "未分批" : row.getBatch();
            HomeBatchStatVO item = new HomeBatchStatVO();
            item.setBatch(batch);
            item.setTotalCount(row.getTotalCount());
            item.setReviewedCount(row.getReviewedCount());
            merged.put(batch, item);
        }
        for (HomeBatchStatVO row : homeMapper.selectPendingBatchStats()) {
            String batch = row.getBatch() == null ? "未分批" : row.getBatch();
            HomeBatchStatVO item = merged.computeIfAbsent(batch, key -> new HomeBatchStatVO());
            item.setBatch(batch);
            item.setPendingCount(row.getPendingCount());
        }
        return new ArrayList<>(merged.values());
    }

    @Override
    public List<HomePendingProjectVO> pendingProjects() {
        return homeMapper.selectPendingProjects();
    }

    @Override
    public List<HomeTaskCoverageVO> taskCoverage() {
        List<HomeTaskCoverageVO> rows = homeMapper.selectTaskCoverage();
        for (HomeTaskCoverageVO row : rows) {
            row.setRangeLabel(rangeLabel(row));
        }
        return rows;
    }

    private String rangeLabel(HomeTaskCoverageVO row) {
        if (row.getProjectCount() == null || row.getProjectCount() <= 0) {
            return "未设置";
        }
        String config = row.getConfigJson();
        if (config == null || config.isBlank()) {
            return "导入清单";
        }
        return config.contains("\"projMode\":\"cond\"") ? "按条件归集" : "导入清单";
    }
}
