package cn.com.css.biz.service;

import cn.com.css.biz.dto.RuleExcludeRequest;
import cn.com.css.biz.dto.StrategyResolveVO;
import cn.com.css.biz.dto.StrategySaveRequest;
import cn.com.css.biz.dto.StrategyVO;
import cn.com.css.biz.entity.BizProjectRuleExclude;
import cn.com.css.biz.entity.BizRuleStrategy;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;

import java.util.List;

/**
 * 评审策略：按项目类型与资金投向领域组合规则集，解析项目适用规则清单，并支持单项目临时取消留痕。
 */
public interface StrategyService {

    PageResult<StrategyVO> page(PageQuery query, String keyword, String analysisType, String status);

    List<StrategyVO> listAll(String keyword, String analysisType, String status);

    StrategyVO detail(Long id);

    BizRuleStrategy create(StrategySaveRequest request, String operator);

    BizRuleStrategy update(Long id, StrategySaveRequest request, String operator);

    BizRuleStrategy updateStatus(Long id, String status, String operator);

    void delete(Long id);

    /**
     * 解析项目适用规则清单：生效策略 → 关联生效规则 → 剔除该项目临时取消的规则。
     */
    StrategyResolveVO resolve(String projectType, String fundField, Long projectId);

    BizProjectRuleExclude exclude(RuleExcludeRequest request, String operator);

    List<BizProjectRuleExclude> exclusions(Long projectId);

    void restore(Long id, String operator);
}
