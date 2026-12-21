package cn.com.css.biz.ai;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AiKeyCipherTest {

    private final AiKeyCipher cipher = new AiKeyCipher(
            "0123456789abcdeffedcba9876543210", "000102030405060708090a0b0c0d0e0f");

    @Test
    @DisplayName("密钥加密后带 enc 前缀，可解密还原")
    void shouldEncryptAndDecrypt() {
        String encrypted = cipher.encrypt("sk-deepseek-1234567890");

        assertThat(encrypted).startsWith("enc:").doesNotContain("sk-deepseek");
        assertThat(cipher.decrypt(encrypted)).isEqualTo("sk-deepseek-1234567890");
    }

    @Test
    @DisplayName("历史明文值原样返回，空值返回空串")
    void shouldKeepPlainTextCompatible() {
        assertThat(cipher.decrypt("sk-legacy-plain")).isEqualTo("sk-legacy-plain");
        assertThat(cipher.decrypt("")).isEmpty();
        assertThat(cipher.decrypt(null)).isEmpty();
        assertThat(cipher.encrypt(" ")).isEmpty();
    }

    @Test
    @DisplayName("密文损坏时按未配置处理，不抛异常")
    void shouldReturnEmptyOnBrokenCipher() {
        assertThat(cipher.decrypt("enc:not-a-hex-value")).isEmpty();
    }

    @Test
    @DisplayName("掩码只保留首尾四位")
    void shouldMaskKey() {
        assertThat(cipher.mask("sk-1234567890abcdef")).isEqualTo("sk-1********cdef");
        assertThat(cipher.mask("short")).isEqualTo("********");
        assertThat(cipher.mask("")).isEmpty();
    }
}
