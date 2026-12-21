package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.Map;

/**
 * 提示词 A/B 对比请求（T11-03）。
 *
 * <p>基准与对比两侧可选同一版本，此时配合不同的思考开关即为「思考开关对比」。
 */
@Data
public class AiPromptAbRequest {

    /** TRIAL 试跑对比 / BATCH 问题集批量 */
    @NotBlank(message = "请选择对比方式")
    private String mode;

    @NotBlank(message = "请选择调用场景")
    private String scene;

    private String variant;

    @NotNull(message = "请选择基准提示词版本")
    private Long basePromptId;

    private Boolean baseThinking;

    @NotNull(message = "请选择对比提示词版本")
    private Long targetPromptId;

    private Boolean targetThinking;

    /** 试跑输入变量，键为占位符名称 */
    private Map<String, String> input;

    /** 批量对比：限定知识库，为空表示全库 */
    private Long libId;

    private Integer topK;

    /** 批量对比：单次题数上限，默认 10，最多 20 */
    private Integer limit;
}
