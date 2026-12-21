package cn.com.css.open.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 换取访问令牌请求（T11-13）：client_credentials 式，用 AppKey / AppSecret 换短期 access_token。
 */
@Data
public class OpenTokenRequest {

    @NotBlank(message = "请填写 appKey")
    @Size(max = 64, message = "appKey 长度不合法")
    private String appKey;

    @NotBlank(message = "请填写 appSecret")
    @Size(max = 128, message = "appSecret 长度不合法")
    private String appSecret;
}
