package cn.com.css.biz.ai;

import java.util.List;

/**
 * 内置默认提示词（T11-03）：仅覆盖当前真实调用模型的场景与变体。
 *
 * <p>与 V57 迁移预置的内置 v1 版本文本保持一致；数据库缺少已发布版本时回落此处，
 * 保证提示词纳管前后运行行为不变。新增场景时必须同步迁移种子与本清单。
 */
public final class AiPromptDefaults {

    public record DefaultPrompt(String scene, String variant, String system, String userTemplate,
                                List<String> variables) {
    }

    public static final String SCENE_QA = "QA";
    public static final String SCENE_INDICATOR = "INDICATOR";
    public static final String SCENE_RULE = "RULE";

    private static final List<DefaultPrompt> ALL = List.of(
            new DefaultPrompt(SCENE_QA, "DEFAULT",
                    "你是专项债券项目审核助手。只能依据给定的知识库资料片段回答，资料未覆盖的内容必须明确答复“资料未提及”，"
                            + "不得编造数据、页码、文号或结论；回答控制在 300 字内，并用 [序号] 标注依据片段。",
                    "知识库资料片段：\n{{context}}\n问题：{{query}}",
                    List.of("query", "context")),
            new DefaultPrompt(SCENE_INDICATOR, "SINGLE",
                    "你是专项债券项目审核专家。请从给定材料片段中提取指定指标值，只输出 JSON，不要输出其他内容："
                            + "{\"value\":\"提取值，未取到留空字符串\",\"basis\":\"支撑该值的原文依据片段，逐字摘录\",\"page\":页码整数，未定位填0,"
                            + "\"confidence\":0.0到1.0之间的置信度,\"found\":true或false}",
                    "材料名称：{{docName}}\n指标名称：{{indicator}}\n提取要求：{{requirement}}\n材料片段：\n{{context}}",
                    List.of("docName", "indicator", "requirement", "context")),
            new DefaultPrompt(SCENE_INDICATOR, "BATCH",
                    "你是专项债券项目审核专家。请从给定材料片段中一次性提取多个指标值，只输出 JSON 对象，"
                            + "键为指标编号，值为 {\"value\":\"...\",\"basis\":\"...\",\"page\":0,\"confidence\":0.0,\"found\":true}，不要输出其他内容。",
                    "材料片段：\n{{context}}\n待提取指标：\n{{indicators}}",
                    List.of("context", "indicators")),
            new DefaultPrompt(SCENE_RULE, "DEFAULT",
                    "你是专项债券项目审核专家。依据给定规则研判材料文本，只输出 JSON，不要输出其他内容："
                            + "{\"conclusion\":\"PASS|FAIL|INSUFFICIENT\",\"basis\":\"判定依据与原文摘录\",\"confidence\":0.0}",
                    "规则编号：{{code}}\n规则名称：{{name}}\n评审内容：{{content}}\n待判定文本：\n{{text}}",
                    List.of("code", "name", "content", "text")));

    private AiPromptDefaults() {
    }

    public static List<DefaultPrompt> all() {
        return ALL;
    }

    /** 场景是否已纳管提示词 */
    public static boolean sceneSupported(String scene) {
        return ALL.stream().anyMatch(item -> item.scene().equals(scene));
    }

    /** 该场景支持的变体，未知场景返回空列表 */
    public static List<String> variants(String scene) {
        return ALL.stream().filter(item -> item.scene().equals(scene))
                .map(DefaultPrompt::variant).toList();
    }

    /** 返回内置默认提示词，场景或变体不支持时返回 null */
    public static DefaultPrompt find(String scene, String variant) {
        return ALL.stream()
                .filter(item -> item.scene().equals(scene) && item.variant().equals(variant))
                .findFirst().orElse(null);
    }

    /** 该场景变体的必需占位符（按内置声明顺序，便于落库展示保持一致），不支持时返回空列表 */
    public static List<String> variables(String scene, String variant) {
        DefaultPrompt prompt = find(scene, variant);
        return prompt == null ? List.of() : prompt.variables();
    }
}
