package cn.com.css.biz.dto;

import lombok.Data;

/** 知识库级切片策略配置：内置预设或 CUSTOM + 自定义参数 JSON，空策略表示沿用全局 */
@Data
public class KbSliceStrategyRequest {

    private String sliceStrategy;

    private String sliceConfig;
}
