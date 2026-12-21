package cn.com.css.biz.integration;

import cn.com.css.common.crypto.Sm4Util;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 对接密钥的落库加解密：SM4-CBC，密文统一加 {@code enc:} 前缀。
 * 历史明文原样返回；解密失败按未配置处理，不阻断启动。
 */
@Component
public class IntegrationSecretCipher {

    private static final Logger log = LoggerFactory.getLogger(IntegrationSecretCipher.class);
    private static final String PREFIX = "enc:";

    private final String keyHex;
    private final String ivHex;

    public IntegrationSecretCipher(@Value("${app.security.sm4-key}") String keyHex,
                                   @Value("${app.security.sm4-iv:000102030405060708090a0b0c0d0e0f}") String ivHex) {
        this.keyHex = keyHex;
        this.ivHex = ivHex;
    }

    public String encrypt(String plain) {
        if (plain == null || plain.isBlank()) {
            return "";
        }
        return PREFIX + Sm4Util.encryptCbcHex(keyHex, ivHex, plain.trim());
    }

    public String decrypt(String stored) {
        if (stored == null || stored.isBlank()) {
            return "";
        }
        if (!stored.startsWith(PREFIX)) {
            return stored.trim();
        }
        try {
            return Sm4Util.decryptCbcHex(keyHex, ivHex, stored.substring(PREFIX.length()));
        } catch (RuntimeException e) {
            log.warn("对接密钥解密失败，按未配置处理：{}", e.getMessage());
            return "";
        }
    }

    public String mask(String plain) {
        if (plain == null || plain.isBlank()) {
            return "";
        }
        String value = plain.trim();
        if (value.length() <= 8) {
            return "********";
        }
        return value.substring(0, 4) + "********" + value.substring(value.length() - 4);
    }
}
