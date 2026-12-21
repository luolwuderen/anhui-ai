package cn.com.css.biz.ai.enums;

import java.util.Arrays;

/**
 * 已接入的模型供应商：均为 OpenAI 兼容协议，差异仅在地址、凭据与模型名。
 */
public enum AiProviderCode {

    DEEPSEEK("deepseek", "DeepSeek"),
    QWEN("qwen", "通义千问");

    private final String code;
    private final String label;

    AiProviderCode(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String code() {
        return code;
    }

    public String label() {
        return label;
    }

    public static AiProviderCode of(String code) {
        if (code == null) {
            return null;
        }
        return Arrays.stream(values())
                .filter(item -> item.code.equalsIgnoreCase(code.trim()))
                .findFirst()
                .orElse(null);
    }
}
