package cn.com.css.biz.dto;

import lombok.Data;

/**
 * 单个供应商的接入视图：密钥只返回值掩码与是否已配置，不回传明文或密文。
 */
@Data
public class AiProviderVO {

    private String code;
    private String name;
    private String baseUrl;
    /** 掩码后的密钥，未配置为空 */
    private String apiKeyMasked;
    private boolean apiKeyConfigured;
    private String fastModel;
    private String mainModel;
    private String reviewModel;
    private boolean enabled;
    /** 地址与密钥齐备且启用时为 true */
    private boolean usable;
}
