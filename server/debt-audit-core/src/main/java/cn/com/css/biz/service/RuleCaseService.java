package cn.com.css.biz.service;

import cn.com.css.biz.dto.RuleCaseRunVO;
import cn.com.css.biz.entity.BizRuleCase;

import java.util.List;
import java.util.Map;

/**
 * 规则用例集：正向 / 反向 / 边界 / 依据不足场景的维护与回归执行。
 */
public interface RuleCaseService {

    List<BizRuleCase> list(Long ruleId);

    BizRuleCase create(Long ruleId, BizRuleCase request);

    BizRuleCase update(Long id, BizRuleCase request);

    void delete(Long id);

    /**
     * 单规则回归：逐条执行用例并回写最近结论与通过状态。
     */
    RuleCaseRunVO.Summary runRule(Long ruleId);

    /**
     * 全量回归脚本：返回每个有作用例的规则的通过情况。
     */
    Map<String, Object> runAll();
}
