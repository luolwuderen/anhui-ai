package cn.com.css.biz.service;

import cn.com.css.biz.dto.ReportAnnotationRequest;
import cn.com.css.biz.dto.ReportAnnotationVO;
import cn.com.css.biz.dto.ReportDetailVO;
import cn.com.css.biz.dto.ReportMarkCaseRequest;
import cn.com.css.biz.dto.ReportStatsVO;
import cn.com.css.biz.dto.ReportVO;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;

import java.util.List;

public interface ReportService {

    ReportStatsVO stats();

    PageResult<ReportVO> page(PageQuery query, String keyword, String conclusion,
        String status, String caseFlag, String dateFrom, String dateTo);

    ReportDetailVO detail(Long reportId);

    /**
     * 按复核项（任务执行项目 ID）查询最新报告详情。
     */
    ReportDetailVO detailByRunProjectId(Long runProjectId);

    String downloadFileName(Long reportId);

    /**
     * 下载报告 PDF：终稿与已归档使用固化文件并校验 SM3 摘要；初稿按当前正文实时生成。
     * 每次下载累加导出次数并记录时间（审计日志另由控制器留痕）。
     */
    byte[] download(Long reportId);

    ReportVO archive(Long reportId);

    ReportVO markCase(Long reportId, ReportMarkCaseRequest request);

    /**
     * 生成 / 刷新初稿：终稿与已归档报告锁定，不再随数据变化重生成。
     */
    ReportVO generateDraft(Long runProjectId);

    /**
     * 复核提交后生成终稿：锁定正文、写入签章与水印，已归档报告不再变更。
     */
    ReportVO generateFinal(Long runProjectId);

    List<ReportAnnotationVO> annotations(Long reportId);

    ReportAnnotationVO addAnnotation(Long reportId, ReportAnnotationRequest request);

    void deleteAnnotation(Long reportId, Long annotationId);
}
