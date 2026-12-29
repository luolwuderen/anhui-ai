package cn.com.css.biz.service;

import cn.com.css.biz.dto.IndicatorPromptPolishRequest;

/**
 * 指标提取提示词 AI 美化服务。
 */
public interface IndicatorPromptService {

    /**
     * 调用大模型生成或美化指标提取提示词。
     * promptExtract 为空时根据指标名称等信息生成初版提示词；
     * 模型未接入或调用失败时抛出业务异常，不使用本地模板兜底。
     */
    String beautify(Long indicatorId, IndicatorPromptPolishRequest request);
}
