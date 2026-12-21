package cn.com.css.system.dto;

import lombok.Data;

@Data
public class SsoAuthorizeVO {

    /** MOCK 演示模式 / REDIRECT 跳转统一身份认证平台 */
    private String mode;
    private String authorizeUrl;
    private String callbackUrl;
    private String mockUsername;
}
