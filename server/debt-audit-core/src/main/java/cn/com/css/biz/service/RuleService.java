package cn.com.css.biz.service;

import cn.com.css.biz.dto.AiTestResultVO;
import cn.com.css.biz.dto.RuleDetailVO;
import cn.com.css.biz.dto.RuleCategorySaveRequest;
import cn.com.css.biz.dto.RuleSaveRequest;
import cn.com.css.biz.dto.RuleTestResultVO;
import cn.com.css.biz.dto.RuleTreeVO;
import cn.com.css.biz.entity.BizRule;
import cn.com.css.biz.entity.BizRuleCategory;
import cn.com.css.biz.entity.BizRuleVersion;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 规则库：规则定义、类型配置（表达式 / AI 提示词 / 印章）、版本留痕与保存前强制测试。
 */
public interface RuleService {

    RuleTreeVO tree(String keyword, String status);

    List<RuleTreeVO.RuleLiteVO> options();

    /** 全量规则分类（扁平列表，含分类下规则数量）。 */
    List<RuleTreeVO.CategoryVO> categories();

    BizRuleCategory createCategory(RuleCategorySaveRequest request, String operator);

    BizRuleCategory updateCategory(Long id, RuleCategorySaveRequest request, String operator);

    void deleteCategory(Long id, String operator);

    RuleDetailVO detail(Long id);

    BizRule get(Long id);

    List<BizRule> findByIds(Collection<Long> ids);

    BizRule create(RuleSaveRequest request, String operator);

    BizRule update(Long id, RuleSaveRequest request, String operator);

    BizRule updateStatus(Long id, String status, String operator);

    void delete(Long id, String operator);

    /**
     * 批量启用 / 停用：启用对草稿 / 停用 / 归档规则生效（代码规则须已通过表达式测试），
     * 停用仅对生效规则生效；不符合条件的规则计入跳过数，不整体回滚。
     */
    Map<String, Object> batchUpdateStatus(List<Long> ids, String status, String operator);

    /** 批量删除：仅草稿规则可删，其余（生效 / 停用 / 归档）计入跳过数。 */
    Map<String, Object> batchDelete(List<Long> ids, String operator);

    List<BizRuleVersion> history(Long id);

    /**
     * 保存前强制测试：代码逻辑规则须具备表达式、样例数据，且试算可得到明确结论。
     */
    RuleTestResultVO test(String expression, Map<String, Object> sampleData);

    RuleTestResultVO testById(Long id, Map<String, Object> sampleData);

    /**
     * AI 规则试跑：已接入模型通道时走真实模型研判；未接入或模型不可用时按本地规则兜底并明确标注。
     */
    AiTestResultVO aiTest(Long id, String text);

    /**
     * 本地兜底规则试跑：按文本关键字返回结构化结论，带置信度与重试次数。
     */
    AiTestResultVO localAiTest(BizRule rule, String text);
}
