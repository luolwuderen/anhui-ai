package cn.com.css.biz.service;

import cn.com.css.biz.dto.ConclusionConfigVO;
import cn.com.css.biz.dto.ConclusionPreviewRequest;
import cn.com.css.biz.dto.ConclusionPreviewVO;

/**
 * 结论体系：审核项结论要素、项目结论汇总规则与风险等级映射。
 */
public interface ConclusionService {

    ConclusionConfigVO config();

    ConclusionConfigVO save(ConclusionConfigVO config, String operator);

    /**
     * 结论映射试算：按判定规则顺序取首个命中结论，未命中走兜底；风险等级按关键规则不通过数归档。
     */
    ConclusionPreviewVO preview(ConclusionPreviewRequest request);
}
