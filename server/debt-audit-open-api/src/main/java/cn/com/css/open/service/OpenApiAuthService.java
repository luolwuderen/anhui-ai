package cn.com.css.open.service;

import cn.com.css.open.dto.OpenTokenRequest;
import cn.com.css.open.dto.OpenTokenVO;

/**
 * 开放接口凭据换取令牌（T11-13）：校验 AppKey/AppSecret 后签发短期 access_token。
 *
 * <p>凭据错误与停用应用返回同一提示，避免被用于枚举 appKey；换取成功顺带做一次超期日志清理。
 */
public interface OpenApiAuthService {

    OpenTokenVO issueToken(OpenTokenRequest request);
}
