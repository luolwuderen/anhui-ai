package cn.com.css.biz.service;

import cn.com.css.biz.entity.BizIndicator;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 指标真实提取（T05-07 / T05-08 / T05-13）：
 * 单指标提取与多指标合并提取均复用 {@link AiModelGateway}（INDICATOR 场景，快通道），
 * 上下文优先取调用方传入的材料文本，缺省时从知识库按指标/材料检索片段；
 * 未接入模型通道或模型不可用时降级为本地规则兜底，并在结果中明确标注，禁止伪造模型输出。
 */
public interface IndicatorExtractService {

    public static final String METHOD_LLM = "LLM";

    public static final String METHOD_LOCAL = "LOCAL_FALLBACK";

    /**
     * 提取结果（单指标 / 多指标合并通用）。
     */
    public static class Result {
        private String value;
        private String unit;
        private String sourceDoc;
        private Integer sourcePage;
        private String sourceFragment;
        private BigDecimal confidence;
        private boolean found;
        private String missingReason;
        private String model;
        private boolean degraded;
        private String method;
        private String message;

        public String getValue() { return value; }
        public void setValue(String value) { this.value = value; }
        public String getUnit() { return unit; }
        public void setUnit(String unit) { this.unit = unit; }
        public String getSourceDoc() { return sourceDoc; }
        public void setSourceDoc(String sourceDoc) { this.sourceDoc = sourceDoc; }
        public Integer getSourcePage() { return sourcePage; }
        public void setSourcePage(Integer sourcePage) { this.sourcePage = sourcePage; }
        public String getSourceFragment() { return sourceFragment; }
        public void setSourceFragment(String sourceFragment) { this.sourceFragment = sourceFragment; }
        public BigDecimal getConfidence() { return confidence; }
        public void setConfidence(BigDecimal confidence) { this.confidence = confidence; }
        public boolean isFound() { return found; }
        public void setFound(boolean found) { this.found = found; }
        public String getMissingReason() { return missingReason; }
        public void setMissingReason(String missingReason) { this.missingReason = missingReason; }
        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }
        public boolean isDegraded() { return degraded; }
        public void setDegraded(boolean degraded) { this.degraded = degraded; }
        public String getMethod() { return method; }
        public void setMethod(String method) { this.method = method; }
        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
    }

    /** 兜底知识库上下文及其实际检索范围，供工作流节点输出可核查的来源元数据。 */
    record Context(String text, String scope, Long libId, String libName, int hitCount, String message) {

        public static Context empty(String scope, Long libId, String libName, String message) {
            return new Context("", scope, libId, libName, 0, message);
        }
    }

    boolean isModelConfigured();

    /**
     * 单指标真实提取（T05-07）。contextText 为空时从知识库检索。
     */
    Result extractOne(BizIndicator indicator, String contextText, Long projectId);

    /**
     * 试提取专用：上下文来自用户当次上传的本地材料全文解析结果，允许比正式知识库片段更长。
     */
    Result extractTrialOne(BizIndicator indicator, String contextText, Long projectId);

    /**
     * 试提取专用（支持覆盖提取提示词）：promptExtract 非空时作为本次提取词，
     * 为空时回退使用指标已保存的 AI 指标提取提示词。
     */
    Result extractTrialOne(BizIndicator indicator, String contextText, Long projectId, String promptExtract);

    /**
     * 多指标合并提取（T05-08）：同一份材料上下文一次模型调用返回全部指标结果，降低 token 与并发消耗。
     * 模型异常时逐指标降级本地兜底，保证调用方（执行链路）不中断。
     */
    Map<Long, Result> extractMany(List<BizIndicator> indicators, String contextText, Long projectId);

    /**
     * 按材料名从当前用户可见知识库检索并拼接上下文；无项目上下文时保留全局检索口径。
     */
    default String retrieveContext(String projectName, String docName) {
        return retrieveContext(projectName, docName, null).text();
    }

    /**
     * 按项目与材料名检索拼接上下文：传入 projectId 时只检索该项目的项目级知识库，
     * 未绑定项目库也不扩大到全局库，避免其他项目材料串入提取结果。
     */
    Context retrieveContext(String projectName, String docName, Long projectId);

    /** 模型未返回时构造缺失结果，置信度置低并标注原因（T05-10）。 */
    Result missing(BizIndicator indicator, String reason);
}
