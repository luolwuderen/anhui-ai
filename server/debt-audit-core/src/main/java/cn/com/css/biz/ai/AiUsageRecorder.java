package cn.com.css.biz.ai;

import cn.com.css.biz.config.AiModelProperties;
import cn.com.css.biz.entity.BizAiUsage;
import cn.com.css.biz.mapper.BizAiUsageMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 用量记账：写入失败不影响主流程，仅记录告警日志。
 */
@Component
@RequiredArgsConstructor
public class AiUsageRecorder {

    private static final Logger log = LoggerFactory.getLogger(AiUsageRecorder.class);

    private final BizAiUsageMapper usageMapper;
    private final AiModelProperties properties;

    public void record(String scene, String model, int degradeLevel, boolean success,
                       AiChatResult result, String errorCode, long latencyMs) {
        record(scene, model, degradeLevel, success, result, errorCode, latencyMs, null);
    }

    public void record(String scene, String model, int degradeLevel, boolean success,
                       AiChatResult result, String errorCode, long latencyMs, Long projectId) {
        if (!properties.isRecordUsage()) {
            return;
        }
        try {
            BizAiUsage row = new BizAiUsage();
            row.setScene(scene);
            row.setProjectId(projectId);
            row.setModel(model);
            row.setDegradeLevel(degradeLevel);
            row.setSuccess(success ? 1 : 0);
            row.setPromptTokens(result == null ? 0 : result.promptTokens());
            row.setCompletionTokens(result == null ? 0 : result.completionTokens());
            row.setReasoningTokens(result == null ? 0 : result.reasoningTokens());
            row.setTotalTokens(result == null ? 0 : result.totalTokens());
            row.setLatencyMs(latencyMs);
            row.setErrorCode(errorCode);
            row.setCreateTime(LocalDateTime.now());
            usageMapper.insert(row);
        } catch (Exception e) {
            log.warn("模型用量记账失败：{}", e.getMessage());
        }
    }
}
