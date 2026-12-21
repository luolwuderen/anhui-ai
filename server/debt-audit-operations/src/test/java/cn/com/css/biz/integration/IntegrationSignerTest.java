package cn.com.css.biz.integration;

import cn.com.css.common.crypto.Sm3Util;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IntegrationSignerTest {

    private final IntegrationSigner signer = new IntegrationSigner();

    @Test
    @DisplayName("签名与约定拼接顺序一致，同一输入结果稳定")
    void shouldSignDeterministically() {
        IntegrationSigner.SignedHeaders first = signer.sign("ak-1", "sk-1", "{\"a\":1}", 1700000000L);
        IntegrationSigner.SignedHeaders second = signer.sign("ak-1", "sk-1", "{\"a\":1}", 1700000000L);

        String expected = Sm3Util.hmacHex("sk-1", "ak-1\n1700000000\n" + first.nonce() + "\n{\"a\":1}");
        assertThat(first.signature()).isEqualTo(expected);
        assertThat(second.nonce()).isNotEqualTo(first.nonce());
        assertThat(first.appKey()).isEqualTo("ak-1");
        assertThat(first.timestamp()).isEqualTo("1700000000");
    }

    @Test
    @DisplayName("请求体变化会导致签名变化")
    void shouldChangeSignatureWithBody() {
        String first = signer.sign("ak", "sk", "{\"a\":1}", 1L).signature();
        String second = signer.sign("ak", "sk", "{\"a\":2}", 1L).signature();
        assertThat(first).isNotEqualTo(second);
    }
}
