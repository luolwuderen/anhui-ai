package cn.com.css.biz.service;

import cn.com.css.biz.dto.AiPromptSaveRequest;
import cn.com.css.biz.dto.AiPromptVO;

import java.util.List;
import java.util.Map;

/**
 * 场景提示词版本管理与运行时渲染（T11-03）。
 *
 * <p>版本口径：同一「场景 + 变体」内版本号递增，同一时刻最多一个已发布版本；
 * 草稿可编辑，发布后旧版本自动归档保留，归档版本可复制为新草稿复用。
 * 数据库缺少已发布版本时回落 {@link AiPromptDefaults}，保证提示词纳管前后行为一致。
 */
public interface AiPromptService {

    /** 运行时生效的提示词快照 */
    public record ResolvedPrompt(Long id, int version, String system, String userTemplate,
                                 boolean builtinFallback) {
    }

    List<AiPromptVO> prompts(String scene);

    AiPromptVO detail(Long id);

    AiPromptVO create(AiPromptSaveRequest request, String operator);

    AiPromptVO update(Long id, AiPromptSaveRequest request, String operator);

    /** 发布：归档同场景同变体下已有发布版本，再置为当前生效版本 */
    AiPromptVO publish(Long id, String operator);

    /** 复制为新草稿：用于回滚历史版本或基于旧版继续调优 */
    AiPromptVO copy(Long id, String operator);

    void deleteDraft(Long id);

    /** 运行时解析生效提示词：优先数据库已发布版本，缺失时回落内置默认 */
    ResolvedPrompt resolve(String scene, String variant);

    String systemPrompt(String scene, String variant);

    String userPrompt(String scene, String variant, Map<String, String> variables);

    /** 按 {{变量}} 替换模板，缺失变量替换为空并告警，避免把占位符传给模型 */
    String render(String template, Map<String, String> variables);
}
