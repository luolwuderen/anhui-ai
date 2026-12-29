package cn.com.css.biz.dify;

import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.entity.BizIndicatorValue;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.entity.BizTaskRunProjectItem;
import cn.com.css.biz.mapper.BizIndicatorMapper;
import cn.com.css.biz.mapper.BizIndicatorValueMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectItemMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectMapper;
import cn.com.css.common.exception.BizException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dify 工作流写回：指标值与 AI 审核结论。
 *
 * <p>边界：只写 AI 产出字段，不触碰人工确认字段，也不推进任务/复核状态。
 * <ul>
 *   <li>指标值：同一项目的同一指标按「最新一条」覆盖，人工修正值（{@code corrected=1} 且有值）不被覆盖；</li>
 *   <li>审核结论：仅写结论、依据、提示、摘要、定位与风险等级字段，
 *       {@code confirm_*} 与 {@code review_status} 只能由复核页写入；项目已复核完成时拒绝写入。</li>
 * </ul>
 *
 * <p>幂等：指标值按「项目 + 指标编码」定位同一行并更新，重复调用不会产生重复记录；
 * 审核结论按「复核项目 + 审核项 ID」定位更新，重复调用覆盖上一次 AI 结论。
 */
@Service
@RequiredArgsConstructor
public class DifyToolWriteService {

    private static final Logger log = LoggerFactory.getLogger(DifyToolWriteService.class);

    private static final int MAX_WRITE_ITEMS = 200;

    private final BizProjectMapper projectMapper;
    private final BizIndicatorMapper indicatorMapper;
    private final BizIndicatorValueMapper valueMapper;
    private final BizTaskRunProjectMapper runProjectMapper;
    private final BizTaskRunProjectItemMapper itemMapper;

    /** 指标值写回请求：runId/roundNo 可选，缺省时沿用最近一次执行轮次标识。 */
    public record IndicatorValuesRequest(Long runId, Integer roundNo, List<IndicatorValueItem> items) {
    }

    public record IndicatorValueItem(String indicatorCode, String valueText, String unit,
                                     String sourceDoc, Integer sourcePage, String sourceFragment,
                                     BigDecimal confidence, String missingReason) {
    }

    /** 审核结论写回请求：批量，itemId 必须属于路径上的复核项目。 */
    public record ConclusionsRequest(List<ConclusionItem> items) {
    }

    public record ConclusionItem(Long itemId, String conclusion, String basis, String hint,
                                 String summary, String locationFile, String locationField,
                                 String riskLevel) {
    }

    /**
     * 写回项目指标值。
     *
     * <p>前置：项目存在且未删除、items 非空（超出 200 条截断）。
     * 结果：逐条返回 {@code WRITTEN}（新增或覆盖 AI 值）、{@code SKIPPED_MANUAL}'（人工修正值优先）与
     * {@code SKIPPED_EMPTY}（缺少指标编码）。
     */
    @Transactional
    public Map<String, Object> writeIndicatorValues(Long projectId, IndicatorValuesRequest request,
                                                    String operator) {
        BizProject project = projectMapper.selectById(projectId);
        if (project == null || Integer.valueOf(0).equals(project.getStatus())) {
            throw new BizException("项目不存在或已删除");
        }
        List<IndicatorValueItem> items = request == null || request.items() == null
                ? List.of() : request.items();
        if (items.isEmpty()) {
            throw new BizException("请至少提交一条指标值");
        }
        int written = 0;
        int skipped = 0;
        List<Map<String, Object>> results = new ArrayList<>();
        for (IndicatorValueItem item : items) {
            if (results.size() >= MAX_WRITE_ITEMS) {
                break;
            }
            String code = item == null || item.indicatorCode() == null ? "" : item.indicatorCode().trim();
            if (code.isEmpty()) {
                skipped++;
                results.add(result("", "SKIPPED_EMPTY", null));
                continue;
            }
            BizIndicatorValue existing = latestValue(projectId, code);
            if (existing != null && Integer.valueOf(1).equals(existing.getCorrected())
                    && hasText(existing.getValueText())) {
                skipped++;
                results.add(result(code, "SKIPPED_MANUAL", existing.getId()));
                continue;
            }
            if (existing != null) {
                BizIndicatorValue update = new BizIndicatorValue();
                update.setId(existing.getId());
                update.setValueText(item.valueText());
                update.setUnit(item.unit());
                update.setSourceDoc(item.sourceDoc());
                update.setSourcePage(item.sourcePage());
                update.setSourceFragment(truncate(item.sourceFragment(), 2000));
                update.setConfidence(item.confidence());
                update.setMissingReason(item.missingReason());
                update.setUpdateTime(LocalDateTime.now());
                valueMapper.updateById(update);
                written++;
                results.add(result(code, "WRITTEN", existing.getId()));
                continue;
            }
            BizIndicator indicator = indicatorMapper.selectOne(new LambdaQueryWrapper<BizIndicator>()
                    .eq(BizIndicator::getCode, code)
                    .last("limit 1"));
            BizIndicatorValue value = new BizIndicatorValue();
            value.setRunId(request.runId());
            value.setProjectId(projectId);
            value.setProjectCode(project.getProjectCode());
            value.setProjectName(project.getProjectName());
            value.setIndicatorId(indicator == null ? null : indicator.getId());
            value.setIndicatorCode(code);
            value.setIndicatorName(indicator == null ? null : indicator.getName());
            value.setRoundNo(request.roundNo());
            value.setValueText(item.valueText());
            value.setUnit(item.unit());
            value.setSourceDoc(item.sourceDoc());
            value.setSourcePage(item.sourcePage());
            value.setSourceFragment(truncate(item.sourceFragment(), 2000));
            value.setConfidence(item.confidence());
            value.setMissingReason(item.missingReason());
            value.setCorrected(0);
            value.setCreateTime(LocalDateTime.now());
            value.setUpdateTime(LocalDateTime.now());
            valueMapper.insert(value);
            written++;
            results.add(result(code, "WRITTEN", value.getId()));
        }
        log.info("Dify 写回指标值：projectId={}, operator={}, written={}, skipped={}",
                projectId, operator, written, skipped);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("projectId", projectId);
        body.put("written", written);
        body.put("skipped", skipped);
        body.put("count", results.size());
        body.put("items", results);
        return body;
    }

    /**
     * 写回复核项目的 AI 审核结论。
     *
     * <p>前置：复核项目存在且未完成复核（{@code review_status != DONE}）。
     * 结果：逐条返回 {@code WRITTEN} 或 {@code SKIPPED_NOT_FOUND}（审核项不属于该项目）。
     */
    @Transactional
    public Map<String, Object> writeConclusions(Long runProjectId, List<ConclusionItem> items,
                                                String operator) {
        BizTaskRunProject row = runProjectMapper.selectById(runProjectId);
        if (row == null) {
            throw new BizException("复核项目不存在");
        }
        if (BizTaskRunProject.REVIEW_DONE.equals(row.getReviewStatus())) {
            throw new BizException("该项目已完成复核，不允许再写入 AI 审核结论");
        }
        if (items == null || items.isEmpty()) {
            throw new BizException("请至少提交一条审核结论");
        }
        int written = 0;
        int skipped = 0;
        List<Map<String, Object>> results = new ArrayList<>();
        for (ConclusionItem item : items) {
            if (results.size() >= MAX_WRITE_ITEMS) {
                break;
            }
            if (item == null || item.itemId() == null) {
                skipped++;
                results.add(result("", "SKIPPED_EMPTY", null));
                continue;
            }
            BizTaskRunProjectItem target = itemMapper.selectById(item.itemId());
            if (target == null || !runProjectId.equals(target.getRunProjectId())) {
                skipped++;
                results.add(result(String.valueOf(item.itemId()), "SKIPPED_NOT_FOUND", null));
                continue;
            }
            BizTaskRunProjectItem patch = new BizTaskRunProjectItem();
            patch.setId(item.itemId());
            boolean changed = applyConclusion(patch, item);
            if (!changed) {
                skipped++;
                results.add(result(String.valueOf(item.itemId()), "SKIPPED_EMPTY", item.itemId()));
                continue;
            }
            itemMapper.updateById(patch);
            written++;
            results.add(result(String.valueOf(item.itemId()), "WRITTEN", item.itemId()));
        }
        log.info("Dify 写回审核结论：runProjectId={}, operator={}, written={}, skipped={}",
                runProjectId, operator, written, skipped);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("runProjectId", runProjectId);
        body.put("written", written);
        body.put("skipped", skipped);
        body.put("count", results.size());
        body.put("items", results);
        return body;
    }

    /** 仅当值非空时写入对应字段（updateById 默认忽略 null），避免把未提交字段清空。 */
    private static boolean applyConclusion(BizTaskRunProjectItem patch, ConclusionItem item) {
        boolean changed = false;
        if (hasText(item.conclusion())) {
            patch.setConclusion(item.conclusion().trim());
            changed = true;
        }
        if (hasText(item.basis())) {
            patch.setBasis(truncate(item.basis(), 4000));
            changed = true;
        }
        if (hasText(item.hint())) {
            patch.setHint(truncate(item.hint(), 2000));
            changed = true;
        }
        if (hasText(item.summary())) {
            patch.setSummary(truncate(item.summary(), 2000));
            changed = true;
        }
        if (hasText(item.locationFile())) {
            patch.setLocationFile(item.locationFile().trim());
            changed = true;
        }
        if (hasText(item.locationField())) {
            patch.setLocationField(item.locationField().trim());
            changed = true;
        }
        if (hasText(item.riskLevel())) {
            patch.setRiskLevel(item.riskLevel().trim());
            changed = true;
        }
        return changed;
    }

    private BizIndicatorValue latestValue(Long projectId, String indicatorCode) {
        return valueMapper.selectOne(new LambdaQueryWrapper<BizIndicatorValue>()
                .eq(BizIndicatorValue::getProjectId, projectId)
                .eq(BizIndicatorValue::getIndicatorCode, indicatorCode)
                .orderByDesc(BizIndicatorValue::getId)
                .last("limit 1"));
    }

    private static Map<String, Object> result(String indicatorCode, String status, Long id) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("key", indicatorCode);
        row.put("status", status);
        row.put("id", id);
        return row;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String truncate(String text, int limit) {
        if (text == null) {
            return null;
        }
        return text.length() <= limit ? text : text.substring(0, limit);
    }
}
