package cn.com.css.biz.integration;

import java.util.List;
import java.util.Map;

/**
 * 上游待评审项目分页结果：items 保留原始字段，由适配层做映射，客户端不做业务解释。
 * requestId 为上游响应头追踪号，写入同步日志便于现场对账。
 */
public record IntegrationPage(List<Map<String, Object>> items, int total, boolean hasNext, String requestId) {
}
