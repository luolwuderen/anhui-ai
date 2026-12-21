package cn.com.css.biz.integration;

import cn.com.css.common.crypto.Sm3Util;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * 出站请求签名：SM3-HMAC。
 * 待签名串为「appKey + 换行 + 时间戳 + 换行 + nonce + 换行 + 请求体」，
 * 若上游要求其他拼接顺序或使用标准 HMAC-SM3，只需改本类，客户端与编排不变。
 */
@Component
public class IntegrationSigner {

    public SignedHeaders sign(String appKey, String appSecret, String body, long timestampSeconds) {
        String nonce = UUID.randomUUID().toString().replace("-", "");
        String payload = appKey + "\n" + timestampSeconds + "\n" + nonce + "\n" + (body == null ? "" : body);
        String signature = Sm3Util.hmacHex(appSecret, payload);
        return new SignedHeaders(appKey, String.valueOf(timestampSeconds), nonce, signature);
    }

    public record SignedHeaders(String appKey, String timestamp, String nonce, String signature) {
    }
}
