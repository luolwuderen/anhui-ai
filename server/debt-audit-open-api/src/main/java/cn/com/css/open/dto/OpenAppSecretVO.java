package cn.com.css.open.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 开放应用创建 / 重置密钥结果（T11-13）：appSecret 仅此一次返回明文。
 */
@Data
@AllArgsConstructor
public class OpenAppSecretVO {

    private Long id;
    private String appKey;
    /** 明文密钥，仅本次响应返回，平台不留存 */
    private String appSecret;
}
