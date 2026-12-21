package cn.com.css.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.biz.dto.AiUsageSummaryVO.DimensionUsage;
import cn.com.css.biz.dto.AiUsageSummaryVO.PeriodUsage;
import cn.com.css.biz.dto.AiUsageSummaryVO.ProjectUsage;
import cn.com.css.biz.dto.AiUsageSummaryVO.TrendPoint;
import cn.com.css.biz.entity.BizAiUsage;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface BizAiUsageMapper extends BaseMapper<BizAiUsage> {

    PeriodUsage selectPeriod(@Param("since") LocalDateTime since);

    List<DimensionUsage> selectByScene(@Param("since") LocalDateTime since);

    List<DimensionUsage> selectByModel(@Param("since") LocalDateTime since);

    List<ProjectUsage> selectByProject(@Param("since") LocalDateTime since);

    List<TrendPoint> selectTrend(@Param("since") LocalDateTime since);
}
