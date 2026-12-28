package cn.com.css.biz.service;

import cn.com.css.biz.dto.IndicatorOptionVO;
import cn.com.css.biz.dto.SynonymSaveRequest;
import cn.com.css.biz.dto.SynonymTrialVO;
import cn.com.css.biz.entity.BizIndicatorSynonym;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;

import java.util.List;
import java.util.Map;

/**
 * 指标同义词库：词组维护、启停用与同义词试算（归一化后按最长词条命中）。
 */
public interface SynonymService {

    PageResult<BizIndicatorSynonym> page(PageQuery query, String keyword, String indicatorName,
                                         String indicatorCode, String word, String status);

    /**
     * 词库概览：词组总数、启用组数与同义词条数。
     */
    Map<String, Long> stats();

    /**
     * 尚未配置同义词组的末级指标，用于新增/编辑弹窗下拉候选。
     */
    List<IndicatorOptionVO> availableIndicators();

    BizIndicatorSynonym create(SynonymSaveRequest request, String operator);

    BizIndicatorSynonym update(Long id, SynonymSaveRequest request, String operator);

    BizIndicatorSynonym updateStatus(Long id, String status, String operator);

    void delete(Long id);

    SynonymTrialVO trial(String text);
}
