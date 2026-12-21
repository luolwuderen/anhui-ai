package cn.com.css.biz.integration;

import java.util.List;
import java.util.Map;

/**
 * 评审结果回执：accepted / failed 为上游确认的受理与失败数量，
 * errors 保留逐条失败明细（runProjectId / errorCode / message），requestId 用于日志追溯。
 */
public record IntegrationPushAck(boolean success, int accepted, int failed, String receiptNo,
                                 String message, List<Map<String, Object>> errors, String requestId) {
}
