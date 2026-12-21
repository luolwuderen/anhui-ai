package cn.com.css.system.crypto;

import cn.com.css.common.crypto.Sm3Util;
import cn.com.css.common.crypto.Sm4Util;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;

class SmCryptoTest {

    @Test
    @DisplayName("SM3 摘要符合国标测试向量")
    void shouldMatchSm3StandardVector() {
        assertThat(Sm3Util.hex("abc"))
                .isEqualTo("66c7f0f462eeedd9d1f2d46bdc10e4e24167c4875cf2f7a2297da02b8f4ba8e0");
        assertThat(Sm3Util.hmacHex("secret-key", "hello")).hasSize(64);
    }

    @Test
    @DisplayName("SM4 分组加密符合国标测试向量")
    void shouldMatchSm4StandardVector() {
        byte[] key = HexFormat.of().parseHex("0123456789abcdeffedcba9876543210");
        assertThat(HexFormat.of().formatHex(Sm4Util.encryptEcb(key, key)))
                .isEqualTo("681edf34d206965e86b3e94f536e4246");
    }

    @Test
    @DisplayName("SM4 CBC 加解密可还原中文票据载荷")
    void shouldRoundTripCbcPayload() {
        String key = "0123456789abcdeffedcba9876543210";
        String iv = "000102030405060708090a0b0c0d0e0f";
        String plain = "admin|1733900000000|nonce-中文";
        String cipher = Sm4Util.encryptCbcHex(key, iv, plain);
        assertThat(cipher).isNotEqualTo(plain);
        assertThat(Sm4Util.decryptCbcHex(key, iv, cipher)).isEqualTo(plain);
    }
}
