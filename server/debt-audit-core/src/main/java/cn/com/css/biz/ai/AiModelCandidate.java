package cn.com.css.biz.ai;

/**
 * 一次模型调用的解析结果：供应商、接入地址、解密后的凭据与模型名。
 * 降级链按列表顺序依次尝试，序号即降级层级。
 */
public record AiModelCandidate(String provider, String baseUrl, String apiKey, String model) {
}
