package cn.com.css.biz.service;

import cn.com.css.biz.dto.MultimodalRequest;
import cn.com.css.biz.dto.MultimodalVO;

/**
 * 多模态图表与章面理解（T04-19）：Qwen2.5-VL-3B 抽取图表页关键字段，
 * 章面文字与申报单位走相似度比对；模型未部署或低置信时明确转人工。
 */
public interface MultimodalParseService {

    MultimodalVO analyze(MultimodalRequest request);
}
