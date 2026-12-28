package cn.com.css.biz.service;

import cn.com.css.biz.dto.ReportDetailVO;
import cn.com.css.biz.dto.ReviewBatchRequest;
import cn.com.css.biz.dto.ReviewDetailVO;
import cn.com.css.biz.dto.ReviewItemConfirmRequest;
import cn.com.css.biz.dto.ReviewProjectVO;
import cn.com.css.biz.dto.ReviewFlowResultVO;
import cn.com.css.biz.dto.ReviewSubmitRequest;
import cn.com.css.biz.dto.ReviewTaskVO;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;

import java.util.List;

public interface ReviewService {

    List<ReviewTaskVO> tasks();

    PageResult<ReviewProjectVO> page(PageQuery query, Long runId, String stage, String result, String keyword);

    ReviewDetailVO detail(Long runProjectId);

    /**
     * 查看当前复核项目对应的审核报告预览。
     */
    ReportDetailVO reportDetail(Long runProjectId);

    /**
     * 确认单个审核项：首次确认即把项目推进到「复核中」。
     */
    ReviewDetailVO confirmItem(Long runProjectId, Long itemId, ReviewItemConfirmRequest request);

    /**
     * 提交项目整体结论：全部审核项确认后归档为「已复核」，并驱动省市流转状态。
     */
    ReviewFlowResultVO submit(Long runProjectId, ReviewSubmitRequest request);

    /**
     * 一键复核：勾选的项目按 AI 结论确认全部审核项，并统一提交整体结论。
     */
    int batch(ReviewBatchRequest request);
}
