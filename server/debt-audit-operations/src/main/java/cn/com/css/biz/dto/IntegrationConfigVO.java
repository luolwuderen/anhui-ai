package cn.com.css.biz.dto;

import lombok.Data;

/**
 * 对接配置视图：密钥只返回掩码与是否已配置。
 */
@Data
public class IntegrationConfigVO {

    private String baseUrl;
    private String authType;
    private String appKey;
    private String appSecretMasked;
    private boolean appSecretConfigured;
    private Integer timeoutMs;
    private Integer batchSize;
    private boolean enabled;
    private String remark;
}
