package cn.com.css.biz.service;

import cn.com.css.biz.dto.HomeBatchStatVO;
import cn.com.css.biz.dto.HomeOverviewVO;
import cn.com.css.biz.dto.HomeRunVO;
import cn.com.css.biz.dto.HomeTaskCoverageVO;
import cn.com.css.biz.mapper.HomeMapper;
import cn.com.css.biz.service.impl.HomeServiceImpl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class HomeServiceTest {

    @Mock
    private HomeMapper homeMapper;

    private HomeService service;

    @BeforeEach
    void setUp() {
        service = new HomeServiceImpl(homeMapper);
    }

    @Test
    @DisplayName("首页概览：覆盖率、未纳入数、待办与最近执行记录")
    void overviewAggregatesCounts() {
        when(homeMapper.countPendingProjects()).thenReturn(12L);
        when(homeMapper.countProjectsByYear(any(Integer.class))).thenReturn(160L);
        when(homeMapper.countIncludedProjects()).thenReturn(148L);
        when(homeMapper.countReviewByStatus("PENDING")).thenReturn(8L);
        when(homeMapper.countReviewByStatus("DOING")).thenReturn(3L);
        when(homeMapper.countPendingProjectsSince(any())).thenReturn(5L);
        when(homeMapper.selectPendingBatchesSince(any())).thenReturn(List.of("2026年第4批次", "2026年第5批次"));
        HomeRunVO run = new HomeRunVO();
        run.setRunId(9L);
        run.setTaskId(2L);
        run.setTaskName("2026年第3批次在建项目评审");
        run.setRoundNo(2);
        run.setStatus("RUNNING");
        run.setStartTime(LocalDateTime.of(2026, 12, 18, 9, 32));
        when(homeMapper.selectRecentRuns(5)).thenReturn(List.of(run));

        HomeOverviewVO vo = service.overview();

        assertThat(vo.getPendingProjectCount()).isEqualTo(12);
        assertThat(vo.getTotalProjectCount()).isEqualTo(160);
        assertThat(vo.getIncludedProjectCount()).isEqualTo(148);
        assertThat(vo.getUnIncludedCount()).isEqualTo(12);
        assertThat(vo.getCoverageRate()).isEqualTo(93);
        assertThat(vo.getPendingReviewCount()).isEqualTo(8);
        assertThat(vo.getDoingReviewCount()).isEqualTo(3);
        assertThat(vo.getWeekNewPendingCount()).isEqualTo(5);
        assertThat(vo.getWeekNewBatches()).isEqualTo("2026年第4批次、2026年第5批次");
        assertThat(vo.getRecentRuns()).hasSize(1);
    }

    @Test
    @DisplayName("项目批次分布：合并项目库统计与待审核项目数")
    void batchStatsMergesProjectAndCandidateRows() {
        HomeBatchStatVO projectRow = new HomeBatchStatVO();
        projectRow.setBatch("2026年第3批次");
        projectRow.setTotalCount(28);
        projectRow.setReviewedCount(25);
        HomeBatchStatVO candidateRow = new HomeBatchStatVO();
        candidateRow.setBatch("2026年第3批次");
        candidateRow.setPendingCount(3);
        HomeBatchStatVO candidateOnly = new HomeBatchStatVO();
        candidateOnly.setBatch("2026年第5批次");
        candidateOnly.setPendingCount(4);
        when(homeMapper.selectBatchStats(any(Integer.class))).thenReturn(List.of(projectRow));
        when(homeMapper.selectPendingBatchStats()).thenReturn(List.of(candidateRow, candidateOnly));

        List<HomeBatchStatVO> rows = service.batchStats();

        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).getBatch()).isEqualTo("2026年第3批次");
        assertThat(rows.get(0).getTotalCount()).isEqualTo(28);
        assertThat(rows.get(0).getReviewedCount()).isEqualTo(25);
        assertThat(rows.get(0).getPendingCount()).isEqualTo(3);
        assertThat(rows.get(1).getBatch()).isEqualTo("2026年第5批次");
        assertThat(rows.get(1).getPendingCount()).isEqualTo(4);
    }

    @Test
    @DisplayName("任务覆盖明细：项目范围按任务配置归类")
    void taskCoverageResolvesRangeLabel() {
        HomeTaskCoverageVO cond = new HomeTaskCoverageVO();
        cond.setProjectCount(25);
        cond.setConfigJson("{\"projMode\":\"cond\"}");
        HomeTaskCoverageVO imported = new HomeTaskCoverageVO();
        imported.setProjectCount(31);
        imported.setConfigJson("{\"projMode\":\"import\"}");
        HomeTaskCoverageVO empty = new HomeTaskCoverageVO();
        empty.setProjectCount(0);
        when(homeMapper.selectTaskCoverage()).thenReturn(List.of(cond, imported, empty));

        List<HomeTaskCoverageVO> rows = service.taskCoverage();

        assertThat(rows.get(0).getRangeLabel()).isEqualTo("按条件归集");
        assertThat(rows.get(1).getRangeLabel()).isEqualTo("导入清单");
        assertThat(rows.get(2).getRangeLabel()).isEqualTo("未设置");
    }
}
