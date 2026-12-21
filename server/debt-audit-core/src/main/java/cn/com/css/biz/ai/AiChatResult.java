package cn.com.css.biz.ai;

/**
 * 模型调用结果：正文已剥离思考内容，思考内容单独保留用于留痕/排查。
 */
public record AiChatResult(String scene, String model, String content, String reasoning,
                           int promptTokens, int completionTokens, int reasoningTokens,
                           int totalTokens, int degradedLevel, long latencyMs) {

    public boolean degraded() {
        return degradedLevel > 0;
    }
}
