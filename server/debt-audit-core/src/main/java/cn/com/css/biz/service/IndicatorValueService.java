package cn.com.css.biz.service;

import cn.com.css.biz.dto.IndicatorCorrectionRequest;
import cn.com.css.biz.entity.BizIndicatorValue;
import cn.com.css.biz.entity.BizIndicatorValueLog;

import java.util.List;

/**
 * 指标值：按项目 / 指标查看各轮提取结果，人工修正留痕且不影响历史轮次。
 */
public interface IndicatorValueService {

    List<BizIndicatorValue> list(Long projectId, Long indicatorId);

    /**
     * 项目各指标的当前有效值：优先取人工修正值，否则取最新轮次值。
     */
    java.util.Map<String, BizIndicatorValue> effectiveValues(Long projectId);

    /**
     * 覆盖指定任务运行轮次下某项目的指标值：先清理该轮旧产物，再批量写入工作流提取结果。
     */
    void replaceRunValues(Long runId, Long projectId, List<BizIndicatorValue> values);

    List<BizIndicatorValueLog> logs(Long valueId);

    BizIndicatorValue correct(Long valueId, IndicatorCorrectionRequest request, String operator);
}
