package cn.com.css.biz.dto;

/**
 * AI 服务连通性测试结果：success 为真仅表示目标服务按契约返回了有效响应。
 */
public record AiServiceTestVO(String service, String model, boolean success, long latencyMs, String message) {
}
