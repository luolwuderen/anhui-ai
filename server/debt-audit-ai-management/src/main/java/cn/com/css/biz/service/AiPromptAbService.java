package cn.com.css.biz.service;

import cn.com.css.biz.dto.AiPromptAbRequest;
import cn.com.css.biz.dto.AiPromptAbVO;

import java.util.List;

/**
 * 提示词 A/B 对比（T11-03）。
 *
 * <p>对比口径：
 * <ul>
 *   <li>试跑对比：按所选版本占位符录入输入，两版各调用一次模型，保留输出、耗时与 token，不做自动评分，人工判读；</li>
 *   <li>问题集批量：仅 QA 场景通用提示词，逐题复用知识库混合检索召回上下文，两版各生成一次答案，
 *       按 RAG 评测问题集的期望要点统计覆盖率、完整命中、拒答与耗时/token；</li>
 *   <li>两侧可选同一版本并分别开关思考，即为思考开关对比。</li>
 * </ul>
 * 未接入模型通道时直接报错，不落半成品数据、不伪造输出或指标。
 */
public interface AiPromptAbService {

    AiPromptAbVO run(AiPromptAbRequest request, String operator);

    List<AiPromptAbVO> history(String scene);

    AiPromptAbVO detail(Long id);
}
