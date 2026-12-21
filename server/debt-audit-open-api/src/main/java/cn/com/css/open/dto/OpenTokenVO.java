package cn.com.css.open.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 访问令牌响应（T11-13）：后续请求携带 Authorization: Bearer &lt;accessToken&gt;。
 */
@Data
@AllArgsConstructor
public class OpenTokenVO {

    private String accessToken;
    private String tokenType;
    /** 有效期（秒） */
    private long expiresIn;
    private String appKey;
    private Long tenantId;
}
