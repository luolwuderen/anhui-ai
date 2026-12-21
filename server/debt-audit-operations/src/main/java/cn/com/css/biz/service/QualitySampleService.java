package cn.com.css.biz.service;

import cn.com.css.biz.dto.QualitySampleStatsVO;
import cn.com.css.biz.dto.QualitySampleVO;
import cn.com.css.biz.dto.SampleOptionVO;
import cn.com.css.biz.dto.SaveQualitySampleRequest;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;

import java.util.List;

public interface QualitySampleService {

    PageResult<QualitySampleVO> page(PageQuery query, Long batchId, String result, String keyword);

    QualitySampleStatsVO stats(Long batchId);

    /**
     * 抽检录入选项：试点项目 + 该轮次已产出的审核项与 AI 结论。
     */
    List<SampleOptionVO> options(Long batchId);

    Long create(SaveQualitySampleRequest request);
}
