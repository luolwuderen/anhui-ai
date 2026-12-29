package cn.com.css.biz.dto;

import lombok.Data;

/**
 * AI 美化指标提取提示词入参：允许 promptExtract 为空，此时按指标信息自动生成。
 */
@Data
public class IndicatorPromptPolishRequest {

    /** 页面当前填写的提取提示词，可为空 */
    private String promptExtract;
    /** 页面当前指标名称，缺省时取数据库中的指标名称 */
    private String name;
    /** 页面当前片段提取方式，缺省时取数据库配置 */
    private String fragmentMode;
}
