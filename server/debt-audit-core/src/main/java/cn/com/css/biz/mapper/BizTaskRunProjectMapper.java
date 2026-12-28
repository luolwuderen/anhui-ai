package cn.com.css.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import cn.com.css.biz.dto.ExecRecordProjectVO;
import cn.com.css.biz.dto.ReviewProjectVO;
import cn.com.css.biz.dto.ReviewTaskVO;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.common.annotation.DataScope;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface BizTaskRunProjectMapper extends BaseMapper<BizTaskRunProject> {

    List<BizTaskRunProject> selectByRunId(@Param("runId") Long runId);

    /**
     * 增量轮次的列表基线：最近一次全量轮次及其后的全部增量轮次所覆盖的项目。
     * 没有全量轮次时回退为该任务全部执行明细。
     */
    List<Long> selectBaselineProjectIds(@Param("taskId") Long taskId);

    List<ExecRecordProjectVO> selectRecordProjects(@Param("runId") Long runId);

    void resetRunning(@Param("runId") Long runId);

    /**
     * 复核任务下拉：每个任务取最近一轮（已完成 / 已中断）的复核进度。
     */
    @DataScope(table = "biz_task")
    List<ReviewTaskVO> selectReviewTasks(@Param("assigneeId") Long assigneeId);

    @DataScope(table = "biz_task")
    IPage<ReviewProjectVO> selectReviewPage(IPage<ReviewProjectVO> page,
                                            @Param("runId") Long runId,
                                            @Param("stage") String stage,
                                            @Param("result") String result,
                                            @Param("keyword") String keyword,
                                            @Param("assigneeId") Long assigneeId);

    ReviewProjectVO selectReviewProject(@Param("runProjectId") Long runProjectId);
}
