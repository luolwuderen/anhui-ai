package cn.com.css.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import cn.com.css.biz.dto.ReportStatsVO;
import cn.com.css.biz.dto.ReportVO;
import cn.com.css.biz.entity.BizAuditReport;
import cn.com.css.common.annotation.DataScope;
import org.apache.ibatis.annotations.Param;

public interface BizAuditReportMapper extends BaseMapper<BizAuditReport> {

    @DataScope(table = "biz_task")
    IPage<ReportVO> selectReportPage(IPage<ReportVO> page,
                                     @Param("keyword") String keyword,
                                     @Param("conclusion") String conclusion,
                                     @Param("status") String status,
                                     @Param("caseFlag") Integer caseFlag,
                                     @Param("dateFrom") String dateFrom,
                                     @Param("dateTo") String dateTo);

    @DataScope(table = "biz_task")
    ReportStatsVO selectReportStats();

    int countByRunProject(@Param("runProjectId") Long runProjectId);

    int countByReportNo(@Param("reportNo") String reportNo);
}
