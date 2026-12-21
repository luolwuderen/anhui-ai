package cn.com.css.biz.dto;

import lombok.Data;

/**
 * 保存对接配置：appSecret 为空表示保持原密钥不变。
 */
@Data
public class IntegrationConfigSaveRequest {

    private String baseUrl;
    private String authType;
    private String appKey;
    private String appSecret;
    private Integer timeoutMs;
    private Integer batchSize;
    private Boolean enabled;
    private String remark;
}
