package cn.com.css.biz.service;

import cn.com.css.biz.dto.RagEvalBoardVO;
import cn.com.css.biz.dto.RagEvalCaseRequest;
import cn.com.css.biz.dto.RagEvalCaseVO;
import cn.com.css.biz.dto.RagEvalCompareVO;
import cn.com.css.biz.dto.RagEvalRunRequest;
import cn.com.css.biz.entity.BizRagEvalBatch;
import cn.com.css.biz.entity.BizRagEvalDetail;

import java.util.List;

/**
 * RAG 评测（T11-01）：问题集维护、批量评测与明细导出。
 *
 * <p>指标口径：
 * <ul>
 *   <li>命中率：top-k 任一片段命中至少 1 个期望要点，且配置了标准出处时该片段来自该文档；</li>
 *   <li>召回率 recall@k：该题 top-k 覆盖的要点数 / 要点总数，按题平均；</li>
 *   <li>引用准确率：仅统计配置了标准出处的题目，按题计算「来自标准出处且含要点的结果数 / 该题结果数」后取平均，
 *       无结果记 0；未配置出处的题目不计入，分母为 0 时返回空值，不伪造分数。</li>
 * </ul>
 * 检索复用 {@link KbService#search}，评测过程只读知识库，不修改索引与切片。
 */
public interface RagEvalService {

    List<RagEvalCaseVO> cases(Long libId, String status);

    RagEvalCaseVO saveCase(Long id, RagEvalCaseRequest request);

    void deleteCase(Long id);

    /**
     * 执行一次评测：读取启用的题目，逐题调用混合检索并按口径计算指标，落批次与明细后返回批次汇总。
     */
    BizRagEvalBatch run(RagEvalRunRequest request, String operator);

    List<BizRagEvalBatch> batches();

    /**
     * 评测看板（T11-02）：最近批次指标、批次趋势与按知识库/检索方式聚合，只读。
     *
     * @param limit 窗口批次数，默认 20，最大 50
     * @param libId 检索范围，为空表示不限
     */
    RagEvalBoardVO board(Integer limit, Long libId);

    /**
     * 批次对比（T11-02）：两次批次的指标差与逐题变化，逐题按问题集 ID 对齐，已删除问题回落到问题文本。
     */
    RagEvalCompareVO compare(Long baseId, Long targetId);

    BizRagEvalBatch batch(Long id);

    List<BizRagEvalDetail> details(Long batchId);

    /** 明细 CSV：批次汇总 + 逐题命中/召回/引用情况，口径与页面一致 */
    byte[] exportCsv(Long batchId);
}
