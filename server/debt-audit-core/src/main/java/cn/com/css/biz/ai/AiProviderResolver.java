package cn.com.css.biz.ai;

import cn.com.css.biz.ai.enums.AiChatScene;

import java.util.List;
import java.util.Map;

/**
 * 模型供应商解析（本轮新增）：
 * 场景覆盖 → 全局默认参数 → yml 默认，逐级回落；按场景模型档位生成「同商降级 + 跨商兜底」候选链。
 * 数据库配置优先于 yml，yml 负责环境变量注入与历史单通道兼容；读取结果缓存 5 秒，写操作主动失效。
 */
public interface AiProviderResolver {

    /** 全局默认供应商参数键（category=AI） */
    public static final String ACTIVE_KEY = "ai.provider.active";

    /** 单通道兜底供应商编码 */
    public static final String FALLBACK_PROVIDER = "default";

    /** 一次性读取的配置快照。 */
    public record Snapshot(Map<String, AiProviderSettings> providers, String active,
                           Map<String, String> sceneRoutes, boolean fallbackConfigured) {
    }

    /** 当前场景的候选链：首选供应商各档模型，随后另一供应商同档模型，最后旧单通道。 */
    List<AiModelCandidate> candidates(AiChatScene scene);

    /** 是否有任一可用通道（含旧单通道）。 */
    boolean available();

    Snapshot snapshot();

    AiProviderSettings provider(String code);

    String activeCode();

    void invalidate();
}
