package cn.com.css.biz.agentwork;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Map;

/**
 * AgentWork 嵌入票据签发：v1.payload.signature。
 *
 * <p>只负责服务端签发，验签与一次性校验由 AgentWork 门户完成。</p>
 */
public final class EmbedTicketCodec {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String VERSION = "v1";
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private EmbedTicketCodec() {
    }

    public static String issue(Map<String, Object> claims, String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("AgentWork embed secret is blank");
        }
        String payload = encodePayload(claims);
        String signingContent = VERSION + "." + payload;
        String signature = sign(signingContent, secret);
        return signingContent + "." + signature;
    }

    /** 供测试和密钥校验使用：对 v1.payload 计算恒定时间比较的 HMAC。 */
    public static boolean verify(String ticket, String secret) {
        if (ticket == null || secret == null || secret.isBlank()) {
            return false;
        }
        String[] parts = ticket.split("\\.", 3);
        if (parts.length != 3 || !VERSION.equals(parts[0])) {
            return false;
        }
        String expected = sign(VERSION + "." + parts[1], secret);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                parts[2].getBytes(StandardCharsets.UTF_8));
    }

    public static String decodePayload(String ticket) {
        String[] parts = ticket == null ? new String[0] : ticket.split("\\.", 3);
        if (parts.length != 3) {
            throw new IllegalArgumentException("Invalid embed ticket");
        }
        return new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
    }

    private static String encodePayload(Map<String, Object> claims) {
        try {
            byte[] json = OBJECT_MAPPER.writeValueAsBytes(claims);
            return ENCODER.encodeToString(json);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to encode embed ticket payload", e);
        }
    }

    private static String sign(String content, String secret) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            return ENCODER.encodeToString(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("Failed to sign embed ticket", e);
        }
    }
}
