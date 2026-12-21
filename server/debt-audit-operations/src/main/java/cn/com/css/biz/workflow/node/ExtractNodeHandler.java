package cn.com.css.biz.workflow.node;

import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.entity.BizIndicatorValue;
import cn.com.css.biz.mapper.BizIndicatorMapper;
import cn.com.css.biz.service.IndicatorExtractService;
import cn.com.css.biz.service.IndicatorValueService;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.engine.WorkflowNodeHandler;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 指标提取节点：按指标范围（分类编码或分类名称，留空取全量启用指标）加载指标，
 * 复用 {@link IndicatorExtractService} 一次模型调用合并提取，输出结构化指标值与出处。
 *
 * <p>未接入模型通道时服务会降级本地规则兜底并在每条结果标注 method=LOCAL_FALLBACK，
 * 节点原样透出降级标记与缺失原因，不伪造指标值。
 */
@Component
public class ExtractNodeHandler implements WorkflowNodeHandler {

    /** 单次提取的指标上限，避免一次模型调用超出上下文窗口 */
    private static final int MAX_INDICATORS = 50;
    private static final Logger log = LoggerFactory.getLogger(ExtractNodeHandler.class);

    private final BizIndicatorMapper indicatorMapper;
    private final IndicatorExtractService extractService;
    private final IndicatorValueService indicatorValueService;

    public ExtractNodeHandler(BizIndicatorMapper indicatorMapper,
                              IndicatorExtractService extractService,
                              IndicatorValueService indicatorValueService) {
        this.indicatorMapper = indicatorMapper;
        this.extractService = extractService;
        this.indicatorValueService = indicatorValueService;
    }

    @Override
    public Set<String> types() {
        return Set.of(WorkflowNodeTypes.EXTRACT);
    }

    @Override
    public String label() {
        return "指标提取";
    }

    @Override
    public String description() {
        return "按指标库配置抽取指标值、证据与页码，未接入模型时如实标注降级方式";
    }

    @Override
    public Set<String> produces() {
        return Set.of("indicators");
    }

    @Override
    public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input, Map<String, Object> context) {
        Map<String, Object> output = NodeSupport.passthrough(input);
        String scope = NodeSupport.config(node, "indicatorScope");
        List<BizIndicator> indicators = loadIndicators(scope);
        if (indicators == null) {
            return degraded(output, "指标分类不存在：" + scope + "，未执行指标提取");
        }
        if (indicators.isEmpty()) {
            return degraded(output, scope == null
                    ? "指标库没有启用状态的指标，未执行指标提取"
                    : "指标范围「" + scope + "」下没有启用状态的指标，未执行指标提取");
        }

        Long projectId = NodeSupport.longValue(input.get("projectId"));
        String contextText = NodeSupport.firstText(input, "text", "content", "context");
        IndicatorExtractService.Context knowledgeContext = null;
        if (contextText == null) {
            knowledgeContext = extractService.retrieveContext(
                    NodeSupport.firstText(input, "projectName"),
                    NodeSupport.firstText(input, "fileName", "docName"), projectId);
            contextText = knowledgeContext.text();
            output.put("contextSource", "KB_RETRIEVAL");
            output.put("knowledgeScope", knowledgeContext.scope());
            if (knowledgeContext.libId() != null) {
                output.put("knowledgeLibId", knowledgeContext.libId());
            }
            if (knowledgeContext.libName() != null) {
                output.put("knowledgeLibName", knowledgeContext.libName());
            }
            output.put("knowledgeHitCount", knowledgeContext.hitCount());
            output.put("knowledgeMessage", knowledgeContext.message());
        } else {
            output.put("contextSource", "UPSTREAM");
        }
        Map<Long, IndicatorExtractService.Result> results =
                extractService.extractMany(indicators, contextText, projectId);

        List<Map<String, Object>> items = new ArrayList<>(indicators.size());
        Set<String> methods = new LinkedHashSet<>();
        int found = 0;
        int missing = 0;
        boolean degraded = false;
        for (BizIndicator indicator : indicators) {
            IndicatorExtractService.Result result = results.get(indicator.getId());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("indicatorId", indicator.getId());
            item.put("code", indicator.getCode());
            item.put("name", indicator.getName());
            putIfPresent(item, "category", indicator.getCategory());
            if (result == null) {
                item.put("found", false);
                item.put("missingReason", "提取服务未返回该指标结果");
                missing++;
                degraded = true;
                items.add(item);
                continue;
            }
            item.put("found", result.isFound());
            if (result.isFound()) {
                item.put("value", result.getValue());
                found++;
            } else {
                item.put("missingReason", result.getMissingReason());
                missing++;
            }
            putIfPresent(item, "unit", result.getUnit());
            putIfPresent(item, "sourceDoc", result.getSourceDoc());
            if (result.getSourcePage() != null && result.getSourcePage() > 0) {
                item.put("sourcePage", result.getSourcePage());
            }
            putIfPresent(item, "sourceFragment", result.getSourceFragment());
            if (result.getConfidence() != null) {
                item.put("confidence", result.getConfidence());
            }
            putIfPresent(item, "method", result.getMethod());
            putIfPresent(item, "model", result.getModel());
            if (result.isDegraded()) {
                item.put("degraded", true);
            }
            putIfPresent(item, "message", result.getMessage());
            if (result.getMethod() != null) {
                methods.add(result.getMethod());
            }
            degraded = degraded || result.isDegraded();
            items.add(item);
        }
        FallbackResult fallback = applyEffectiveValues(projectId, items);
        if (fallback.filled() > 0 || fallback.overridden() > 0) {
            found = (int) items.stream().filter(item -> NodeSupport.text(item.get("value")) != null).count();
            missing = items.size() - found;
        }

        output.put("indicators", items);
        output.put("indicatorCount", items.size());
        output.put("foundCount", found);
        output.put("missingCount", missing);
        if (fallback.filled() > 0) {
            output.put("fallbackCount", fallback.filled());
        }
        if (fallback.overridden() > 0) {
            output.put("correctedOverrideCount", fallback.overridden());
        }
        output.put("extractMethod", methods.isEmpty() ? "NONE" : String.join("+", methods));
        output.put("degraded", degraded);
        output.put("message", "指标提取完成：共 " + items.size() + " 项，取到 " + found
                + " 项，缺失 " + missing + " 项（提取方式 " + output.get("extractMethod")
                + (fallback.filled() > 0 ? "，历史有效/人工修正值补齐 " + fallback.filled() + " 项" : "")
                + (fallback.overridden() > 0 ? "，人工修正值覆盖本次提取 " + fallback.overridden() + " 项" : "")
                + "）");
        persistValues(input, projectId, items, output);
        return output;
    }

    /**
     * 使用同项目历史有效值校正本次提取：
     * 缺失项用最新有效值补齐；已有人工修正值时以人工修正为准覆盖模型结果，防止模型串项目幻觉污染规则与指标面板。
     * 处理项会明确标记 valueSource，避免把历史/修正值误报成本次材料新提取结果。
     */
    private FallbackResult applyEffectiveValues(Long projectId, List<Map<String, Object>> items) {
        if (projectId == null || items.isEmpty()) {
            return FallbackResult.NONE;
        }
        Map<String, BizIndicatorValue> effective;
        try {
            effective = indicatorValueService.effectiveValues(projectId);
        } catch (RuntimeException e) {
            log.warn("读取历史有效指标值失败，跳过指标校正：projectId={}, reason={}", projectId, e.toString());
            return FallbackResult.NONE;
        }
        if (effective == null || effective.isEmpty()) {
            return FallbackResult.NONE;
        }
        int filled = 0;
        int overridden = 0;
        for (Map<String, Object> item : items) {
            String code = NodeSupport.text(item.get("code"));
            BizIndicatorValue previous = code == null ? null : effective.get(code);
            if (previous == null || NodeSupport.text(previous.getValueText()) == null) {
                continue;
            }
            String currentValue = NodeSupport.text(item.get("value"));
            boolean hasCurrent = currentValue != null;
            boolean corrected = Integer.valueOf(1).equals(previous.getCorrected());
            boolean override = hasCurrent && corrected
                    && !currentValue.trim().equals(previous.getValueText().trim());
            if (hasCurrent && !override) {
                continue;
            }
            if (override) {
                overridden++;
            } else if (!hasCurrent) {
                filled++;
            }
            item.put("found", true);
            item.put("value", previous.getValueText().trim());
            item.put("unit", previous.getUnit());
            item.put("sourceDoc", previous.getSourceDoc());
            if (previous.getSourcePage() != null) {
                item.put("sourcePage", previous.getSourcePage());
            }
            item.put("sourceFragment", previous.getSourceFragment());
            if (previous.getConfidence() != null) {
                item.put("confidence", previous.getConfidence());
            }
            item.put("corrected", corrected);
            item.put("override", override);
            item.put("valueSource", corrected
                    ? (override ? "MANUAL_CORRECTED_OVERRIDE" : "MANUAL_CORRECTED")
                    : "HISTORICAL_VALUE");
            item.remove("missingReason");
        }
        return new FallbackResult(filled, overridden);
    }

    private record FallbackResult(int filled, int overridden) {
        private static final FallbackResult NONE = new FallbackResult(0, 0);
    }

    /**
     * 工作流指标产物落库，供执行工作台「查看指标」和后续规则/人工修正复用。
     * 调试运行（无 taskRunId）不落库；落库异常只标注，不反转已完成的提取结果。
     */
    private void persistValues(Map<String, Object> input, Long projectId,
                               List<Map<String, Object>> items, Map<String, Object> output) {
        Long taskRunId = NodeSupport.longValue(input.get("taskRunId"));
        if (taskRunId == null || projectId == null) {
            output.put("indicatorPersisted", false);
            output.put("persistMessage", "非任务执行运行或缺少项目标识，指标结果未写入指标值表");
            return;
        }
        try {
            Integer roundNo = NodeSupport.intValue(input.get("roundNo"), 1);
            String projectCode = NodeSupport.text(input.get("projectCode"));
            String projectName = NodeSupport.text(input.get("projectName"));
            List<BizIndicatorValue> values = new ArrayList<>(items.size());
            for (Map<String, Object> item : items) {
                BizIndicatorValue value = new BizIndicatorValue();
                value.setIndicatorId(NodeSupport.longValue(item.get("indicatorId")));
                value.setIndicatorCode(NodeSupport.text(item.get("code")));
                value.setIndicatorName(NodeSupport.text(item.get("name")));
                value.setProjectCode(projectCode);
                value.setProjectName(projectName);
                value.setRoundNo(roundNo);
                value.setValueText(NodeSupport.text(item.get("value")));
                value.setUnit(NodeSupport.text(item.get("unit")));
                value.setSourceDoc(NodeSupport.text(item.get("sourceDoc")));
                Object page = item.get("sourcePage");
                if (page instanceof Number number) {
                    value.setSourcePage(number.intValue());
                }
                value.setSourceFragment(NodeSupport.text(item.get("sourceFragment")));
                Object confidence = item.get("confidence");
                if (confidence instanceof Number number) {
                    value.setConfidence(java.math.BigDecimal.valueOf(number.doubleValue()));
                }
                value.setMissingReason(NodeSupport.text(item.get("missingReason")));
                value.setCorrected(Boolean.TRUE.equals(item.get("corrected")) ? 1 : 0);
                values.add(value);
            }
            indicatorValueService.replaceRunValues(taskRunId, projectId, values);
            output.put("indicatorPersisted", true);
            output.put("persistedCount", values.size());
        } catch (RuntimeException e) {
            log.warn("工作流指标结果落库失败：taskRunId={}, projectId={}, reason={}",
                    taskRunId, projectId, e.toString());
            output.put("indicatorPersisted", false);
            output.put("persistMessage", "指标结果落库失败：" + e.getMessage());
        }
    }

    /**
     * 按范围加载启用指标：范围为空取全量，否则按分类编码/分类名称定位分类后取其下指标。
     *
     * @return 指标列表；范围无法定位到分类时返回 null
     */
    private List<BizIndicator> loadIndicators(String scope) {
        LambdaQueryWrapper<BizIndicator> wrapper = new LambdaQueryWrapper<BizIndicator>()
                .eq(BizIndicator::getLevel, 2)
                .eq(BizIndicator::getStatus, BizIndicator.STATUS_ENABLED)
                .orderByAsc(BizIndicator::getSortNo)
                .orderByAsc(BizIndicator::getId);
        if (scope != null) {
            BizIndicator group = indicatorMapper.selectOne(new LambdaQueryWrapper<BizIndicator>()
                    .eq(BizIndicator::getLevel, 1)
                    .and(inner -> inner.eq(BizIndicator::getCategory, scope)
                            .or()
                            .eq(BizIndicator::getName, scope))
                    .last("limit 1"));
            if (group == null) {
                return null;
            }
            wrapper.eq(BizIndicator::getParentId, group.getId());
        }
        return indicatorMapper.selectList(wrapper.last("limit " + MAX_INDICATORS));
    }

    private Map<String, Object> degraded(Map<String, Object> output, String reason) {
        output.put("indicators", List.of());
        output.put("indicatorCount", 0);
        output.put("foundCount", 0);
        output.put("missingCount", 0);
        output.put("extractMethod", "NONE");
        output.put("degraded", true);
        output.put("message", reason);
        return output;
    }

    private void putIfPresent(Map<String, Object> target, String key, Object value) {
        String text = NodeSupport.text(value);
        if (text != null) {
            target.put(key, value);
        }
    }
}
