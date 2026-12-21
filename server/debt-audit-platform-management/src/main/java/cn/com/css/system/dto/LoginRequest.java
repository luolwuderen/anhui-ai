package cn.com.css.system.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class LoginRequest {

    @NotBlank(message = "账号不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;

    /** 图形验证码标识，验证码关闭时可为空 */
    private String captchaKey;

    /** 图形验证码内容 */
    private String captchaCode;
}
