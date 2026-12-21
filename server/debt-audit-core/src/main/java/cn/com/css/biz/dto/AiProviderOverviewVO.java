package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

/**
 * 模型接入总览：全局默认、两家供应商配置、七个场景的覆盖关系与旧单通道兜底状态。
 */
@Data
public class AiProviderOverviewVO {

    private String active;
    private boolean fallbackConfigured;
    private List<AiProviderVO> providers;
    private List<AiSceneRouteVO> scenes;
}
