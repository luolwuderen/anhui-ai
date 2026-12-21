package cn.com.css.biz.mapper;

import cn.com.css.biz.dto.HomeBatchStatVO;
import cn.com.css.biz.dto.HomePendingProjectVO;
import cn.com.css.biz.dto.HomeRunVO;
import cn.com.css.biz.dto.HomeTaskCoverageVO;
import cn.com.css.common.annotation.DataScope;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface HomeMapper {

    long countPendingProjects();

    long countPendingProjectsSince(@Param("since") LocalDateTime since);

    List<String> selectPendingBatchesSince(@Param("since") LocalDateTime since);

    long countProjectsByYear(@Param("year") int year);

    @DataScope(table = "biz_task")
    long countIncludedProjects();

    @DataScope(table = "biz_task")
    long countReviewByStatus(@Param("reviewStatus") String reviewStatus);

    @DataScope(table = "biz_task")
    List<HomeRunVO> selectRecentRuns(@Param("limit") int limit);

    List<HomeBatchStatVO> selectBatchStats(@Param("year") int year);

    List<HomeBatchStatVO> selectPendingBatchStats();

    List<HomePendingProjectVO> selectPendingProjects();

    @DataScope(table = "biz_task")
    List<HomeTaskCoverageVO> selectTaskCoverage();
}
