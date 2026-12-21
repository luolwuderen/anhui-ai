package cn.com.css.system.dto;

import lombok.Data;

@Data
public class LoginConfigVO {

    /** 是否启用图形验证码 */
    private boolean captchaEnabled;
    /** SSO_AND_LOCAL / SSO_ONLY */
    private String loginMode;
    /** 是否启用统一身份认证入口 */
    private boolean ssoEnabled;
    /** 是否是本地演示模式（MOCK） */
    private boolean ssoMock;
    private int passwordMinLength;
    private String passwordComplexity;
}
