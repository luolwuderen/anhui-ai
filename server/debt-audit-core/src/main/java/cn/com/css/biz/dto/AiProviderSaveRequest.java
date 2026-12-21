package cn.com.css.biz.dto;

import lombok.Data;

/**
 * 保存供应商配置请求：apiKey 为空表示保持原密钥不变，传入新值则加密覆盖。
 */
@Data
public class AiProviderSaveRequest {

    private String baseUrl;
    private String apiKey;
    private String fastModel;
    private String mainModel;
    private String reviewModel;
    private Boolean enabled;
}
