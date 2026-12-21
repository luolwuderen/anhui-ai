package cn.com.css.biz.ai.enums;

/**
 * AI 服务编码：文档解析、解析小模型、文本向量、向量检索库。
 * 四类服务均非大模型对话通道，配置独立于 DeepSeek / Qwen 供应商。
 */
public enum AiServiceCode {

    PARSE("parse", "文档解析服务"),
    SMALL_MODEL("small-model", "解析小模型服务"),
    SIMILARITY("similarity", "文本向量服务"),
    MILVUS("milvus", "向量检索库");

    private final String code;
    private final String label;

    AiServiceCode(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String code() {
        return code;
    }

    public String label() {
        return label;
    }

    public static AiServiceCode of(String code) {
        if (code == null) {
            return null;
        }
        String value = code.trim().toLowerCase();
        for (AiServiceCode item : values()) {
            if (item.code.equals(value)) {
                return item;
            }
        }
        return null;
    }
}
