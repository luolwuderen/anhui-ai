package cn.com.css.biz.service;

import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.FlowActionRequest;
import cn.com.css.biz.dto.ReviewFlowResultVO;
import cn.com.css.biz.entity.BizTaskRunProject;

public interface AllocFlowService {

    /**
     * 复核结论提交后驱动分配流转状态。未分配给审核人的历史/管理员复核返回 null。
     */
    ReviewFlowResultVO onReviewCompleted(BizTaskRunProject runProject, String finalResult,
                                         String opinion, LoginUser operator);

    /** 市级已复核通过的数据补偿上报省厅。 */
    ReviewFlowResultVO reportToProvince(FlowActionRequest request);

    /** 省厅层级复核通过后审核完成。 */
    ReviewFlowResultVO completeProvinceReview(FlowActionRequest request);

    /** 市/省复核不通过或依据不足时退回下一级补正。 */
    ReviewFlowResultVO returnProject(FlowActionRequest request);
}
