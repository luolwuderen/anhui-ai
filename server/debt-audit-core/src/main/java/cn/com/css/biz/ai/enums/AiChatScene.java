package cn.com.css.biz.ai.enums;

/**
 * 模型调用场景：决定主用模型、默认是否开启思考，以及降级顺序。
 * 口径来源《厂商算力需求填报表 V4》：Qwen3.5 快通道、235B 主力研判、DeepSeek-v4 高风险复核。
 */
public enum AiChatScene {

    FRAGMENT("fast", false),
    INDICATOR("fast", false),
    RULE("main", false),
    RULE_REVIEW("review", true),
    REPORT("fast", false),
    QA("fast", false),
    SIMILARITY("fast", false);

    private final String modelKey;
    private final boolean thinking;

    AiChatScene(String modelKey, boolean thinking) {
        this.modelKey = modelKey;
        this.thinking = thinking;
    }

    public String modelKey() {
        return modelKey;
    }

    public boolean thinking() {
        return thinking;
    }
}
