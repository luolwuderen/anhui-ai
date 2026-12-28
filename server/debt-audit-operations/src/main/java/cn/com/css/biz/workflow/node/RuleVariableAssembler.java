package cn.com.css.biz.workflow.node;

import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.entity.BizIndicatorValue;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizProjectArchive;
import cn.com.css.biz.mapper.BizIndicatorMapper;
import cn.com.css.biz.mapper.BizIndicatorValueMapper;
import cn.com.css.biz.mapper.BizProjectArchiveMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.mapper.SysDictItemMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

import java.beans.PropertyDescriptor;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 规则节点变量装配：
 * 1. 保留运行入参中的显式变量（含 {@code CODE@DOC} 形式）；
 * 2. 将指标提取结果的中文材料名/指标分类归一为规则变量文档编码（SFA/CPB/LGL/UNIT）；
 * 3. 提取节点未覆盖的指标回落到项目指标值表，人工修正值优先；
 * 4. UNIT 类系统填报指标从项目主数据字段读取，不伪造缺失数据。
 */
@Component
public class RuleVariableAssembler {

    public static final String DOC_SFA = "SFA";
    public static final String DOC_CPB = "CPB";
    public static final String DOC_LGL = "LGL";
    public static final String DOC_APR = "APR";
    public static final String DOC_UNIT = "UNIT";

    private static final String DICT_RULE_VAR_DOC = "rule_var_doc";

    /** 指标分类与规则变量文档后缀的结构映射；字典负责维护展示名称。 */
    private static final Map<String, String> CATEGORY_DOC = Map.of(
            "IMPL", DOC_SFA,
            "FIN", DOC_CPB,
            "LAW", DOC_LGL,
            "APR", DOC_APR,
            "UNIT", DOC_UNIT
    );

    /** 兼容指标库历史文档全称/简称；字典名称仍会动态加入别名表。 */
    private static final Map<String, String> DOC_ALIASES = Map.ofEntries(
            Map.entry("实施方案", DOC_SFA),
            Map.entry("项目实施方案", DOC_SFA),
            Map.entry("财务评价报告", DOC_CPB),
            Map.entry("财务评估报告", DOC_CPB),
            Map.entry("财政评价报告", DOC_CPB),
            Map.entry("财评报告", DOC_CPB),
            Map.entry("法律意见书", DOC_LGL),
            Map.entry("批复材料", DOC_APR),
            Map.entry("立项批复", DOC_APR),
            Map.entry("批复文件", DOC_APR),
            Map.entry("项目信息表", DOC_UNIT),
            Map.entry("系统填报", DOC_UNIT),
            Map.entry("系统填报数据", DOC_UNIT),
            Map.entry("填报数据", DOC_UNIT)
    );

    private final SysDictItemMapper dictItemMapper;
    private final BizIndicatorValueMapper indicatorValueMapper;
    private final BizIndicatorMapper indicatorMapper;
    private final BizProjectMapper projectMapper;
    private final BizProjectArchiveMapper projectArchiveMapper;
    private final MaterialEvidenceResolver materialEvidenceResolver;
    private final ProjectComplianceResolver complianceResolver;
    private final BudgetEvidenceResolver budgetEvidenceResolver;
    private final CostEvidenceResolver costEvidenceResolver;
    private final RevenueEvidenceResolver revenueEvidenceResolver;
    private final CurrentIssueEvidenceResolver currentIssueEvidenceResolver;

    public RuleVariableAssembler(SysDictItemMapper dictItemMapper,
                                 BizIndicatorValueMapper indicatorValueMapper,
                                 BizIndicatorMapper indicatorMapper,
                                 BizProjectMapper projectMapper,
                                 BizProjectArchiveMapper projectArchiveMapper,
                                 MaterialEvidenceResolver materialEvidenceResolver,
                                 ProjectComplianceResolver complianceResolver,
                                 BudgetEvidenceResolver budgetEvidenceResolver,
                                 CostEvidenceResolver costEvidenceResolver,
                                 RevenueEvidenceResolver revenueEvidenceResolver,
                                 CurrentIssueEvidenceResolver currentIssueEvidenceResolver) {
        this.dictItemMapper = dictItemMapper;
        this.indicatorValueMapper = indicatorValueMapper;
        this.indicatorMapper = indicatorMapper;
        this.projectMapper = projectMapper;
        this.projectArchiveMapper = projectArchiveMapper;
        this.materialEvidenceResolver = materialEvidenceResolver;
        this.complianceResolver = complianceResolver;
        this.budgetEvidenceResolver = budgetEvidenceResolver;
        this.costEvidenceResolver = costEvidenceResolver;
        this.revenueEvidenceResolver = revenueEvidenceResolver;
        this.currentIssueEvidenceResolver = currentIssueEvidenceResolver;
    }

    public Map<String, Object> assemble(Map<String, Object> input) {
        Map<String, Object> variables = new LinkedHashMap<>();
        if (input == null) {
            return variables;
        }

        // 显式入参变量优先级最高，避免被指标表/提取结果覆盖。
        input.forEach((key, value) -> {
            if (key != null && !(value instanceof Map) && !(value instanceof List)) {
                variables.put(key, value);
            }
        });

        Long projectId = NodeSupport.longValue(input.get("projectId"));
        DocCatalog catalog = loadCatalog();
        Map<String, BizIndicator> indicators = loadIndicatorMetadata();
        Map<String, ResolvedIndicator> resolved = new LinkedHashMap<>();

        loadPersistedValues(projectId, indicators, resolved);
        overlayExtractedValues(input.get("indicators"), indicators, resolved);
        fillSystemValues(projectId, indicators, resolved);
        Map<String, Object> materialVariables = materialEvidenceResolver.resolve(projectId);
        Map<String, Object> complianceVariables = complianceResolver.resolve(projectId);
        Map<String, Object> budgetVariables = budgetEvidenceResolver.resolve(projectId);
        Map<String, Object> costVariables = costEvidenceResolver.resolve(projectId);
        Map<String, Object> revenueVariables = revenueEvidenceResolver.resolve(projectId);
        Map<String, Object> currentIssueVariables = currentIssueEvidenceResolver.resolve(projectId);

        resolved.forEach((code, item) -> {
            if (item.value() == null || item.value().toString().isBlank()) {
                return;
            }
            putVariable(variables, code, item.value(), item.sourceDoc(), item.category(), catalog);
        });
        materialVariables.forEach((key, value) -> {
            if (key != null && value != null) {
                variables.putIfAbsent(key, value);
            }
        });
        complianceVariables.forEach((key, value) -> {
            if (key != null && value != null) {
                variables.putIfAbsent(key, value);
            }
        });
        budgetVariables.forEach((key, value) -> {
            if (key != null && value != null) {
                variables.putIfAbsent(key, value);
            }
        });
        costVariables.forEach((key, value) -> {
            if (key != null && value != null) {
                variables.putIfAbsent(key, value);
            }
        });
        revenueVariables.forEach((key, value) -> {
            if (key != null && value != null) {
                variables.putIfAbsent(key, value);
            }
        });
        currentIssueVariables.forEach((key, value) -> {
            if (key != null && value != null) {
                variables.putIfAbsent(key, value);
            }
        });
        return variables;
    }

    private void loadPersistedValues(Long projectId, Map<String, BizIndicator> metadata,
                                     Map<String, ResolvedIndicator> resolved) {
        if (projectId == null) {
            return;
        }
        List<BizIndicatorValue> rows;
        try {
            rows = indicatorValueMapper.selectList(new LambdaQueryWrapper<BizIndicatorValue>()
                    .eq(BizIndicatorValue::getProjectId, projectId)
                    .orderByDesc(BizIndicatorValue::getRoundNo)
                    .orderByDesc(BizIndicatorValue::getId)
                    .last("limit 1000"));
        } catch (RuntimeException ignored) {
            // 指标值表不可用时仍可使用本次提取结果与系统字段，不阻断规则节点。
            return;
        }
        if (rows == null || rows.isEmpty()) {
            return;
        }

        Map<String, BizIndicatorValue> latest = new LinkedHashMap<>();
        Map<String, BizIndicatorValue> corrected = new LinkedHashMap<>();
        for (BizIndicatorValue row : rows) {
            String code = NodeSupport.text(row.getIndicatorCode());
            if (code == null) {
                continue;
            }
            latest.putIfAbsent(code, row);
            if (Integer.valueOf(1).equals(row.getCorrected()) && hasValue(row.getValueText())) {
                corrected.putIfAbsent(code, row);
            }
        }

        latest.forEach((code, row) -> {
            BizIndicatorValue selected = corrected.getOrDefault(code, row);
            if (!hasValue(selected.getValueText())) {
                return;
            }
            BizIndicator meta = metadata.get(code);
            resolved.put(code, new ResolvedIndicator(
                    selected.getValueText().trim(),
                    selected.getSourceDoc(),
                    meta == null ? null : meta.getCategory(),
                    corrected.containsKey(code)));
        });
    }

    private void overlayExtractedValues(Object rawIndicators, Map<String, BizIndicator> metadata,
                                         Map<String, ResolvedIndicator> resolved) {
        if (!(rawIndicators instanceof List<?> list)) {
            return;
        }
        for (Object element : list) {
            if (!(element instanceof Map<?, ?> item)) {
                continue;
            }
            String code = NodeSupport.text(item.get("code"));
            String value = NodeSupport.text(item.get("value"));
            if (code == null || value == null) {
                continue;
            }
            String sourceDoc = NodeSupport.text(item.get("sourceDoc"));
            String category = NodeSupport.text(item.get("category"));
            if (category == null) {
                BizIndicator meta = metadata.get(code);
                category = meta == null ? null : meta.getCategory();
            }
            ResolvedIndicator existing = resolved.get(code);
            if (existing != null && existing.corrected()) {
                continue;
            }
            resolved.put(code, new ResolvedIndicator(value, sourceDoc, category, false));
        }
    }

    private void fillSystemValues(Long projectId, Map<String, BizIndicator> metadata,
                                  Map<String, ResolvedIndicator> resolved) {
        if (projectId == null) {
            return;
        }
        boolean hasSystemIndicator = metadata.values().stream()
                .anyMatch(indicator -> DOC_UNIT.equals(CATEGORY_DOC.get(indicator.getCategory()))
                        || isUnitCode(indicator.getCode()));
        if (!hasSystemIndicator) {
            return;
        }
        BizProject project;
        try {
            project = projectMapper.selectById(projectId);
        } catch (RuntimeException ignored) {
            return;
        }
        if (project == null) {
            return;
        }
        BizProjectArchive archive = loadArchive(projectId);
        metadata.forEach((code, indicator) -> {
            if (!DOC_UNIT.equals(CATEGORY_DOC.get(indicator.getCategory())) && !isUnitCode(code)) {
                return;
            }
            ResolvedIndicator existing = resolved.get(code);
            // 人工修正值代表审核员确认，优先级高于系统字段自动装配。
            if (existing != null && existing.corrected() && hasValue(existing.value())) {
                return;
            }
            String value = readProjectField(indicator.getFieldName(), project);
            String sourceDoc = indicator.getDocName();
            if (!hasValue(value)) {
                value = readArchiveField(code, archive);
                if (value != null) {
                    sourceDoc = "项目一户式档案";
                }
            }
            if (hasValue(value)) {
                // UNIT 是系统填报口径：模型误提取或历史指标值不能挡住权威字段。
                resolved.put(code, new ResolvedIndicator(value, sourceDoc, DOC_UNIT, false));
            } else if (existing != null && !existing.corrected()) {
                // 系统字段缺失时，不把文档提取值伪装成 @UNIT 权威值；交由规则输出依据不足。
                resolved.remove(code);
            }
        });
    }

    private BizProjectArchive loadArchive(Long projectId) {
        try {
            return projectArchiveMapper.selectById(projectId);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /**
     * 项目主表仅保留基础字段；总投资、建设状态、开工日期、覆盖倍数等一户式档案字段
     * 从 biz_project_archive 读取，避免因历史 field_name 与主表实体不一致而永远缺值。
     */
    private String readArchiveField(String indicatorCode, BizProjectArchive archive) {
        if (archive == null || indicatorCode == null) {
            return null;
        }
        Object value = switch (indicatorCode) {
            case "UNIT-002" -> archive.getInvestAmount();
            case "UNIT-005" -> archive.getBuildStatus();
            case "UNIT-006" -> archive.getStartDate();
            case "UNIT-014" -> archive.getPlanFinishDate();
            case "UNIT-015" -> archive.getCapitalRatio();
            case "UNIT-016" -> archive.getFundUsageRatio();
            case "UNIT-017" -> archive.getCapitalFlag();
            case "UNIT-018" -> archive.getIssuedAmount();
            default -> null;
        };
        return value == null ? null : NodeSupport.text(value);
    }

    private String readProjectField(String fieldName, BizProject project) {
        if (fieldName == null || fieldName.isBlank()) {
            return null;
        }
        String property = fieldName.trim();
        if (property.startsWith("t_")) {
            property = property.substring(2);
        }
        property = snakeToCamel(property);
        try {
            PropertyDescriptor descriptor = BeanUtils.getPropertyDescriptor(BizProject.class, property);
            if (descriptor == null || descriptor.getReadMethod() == null) {
                return null;
            }
            Object value = descriptor.getReadMethod().invoke(project);
            return value == null ? null : NodeSupport.text(value);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private void putVariable(Map<String, Object> variables, String code, Object value,
                             String sourceDoc, String category, DocCatalog catalog) {
        putIfAbsent(variables, code, value);
        String docCode = catalog.resolve(sourceDoc, category);
        if (docCode != null) {
            putIfAbsent(variables, code + "@" + docCode, value);
        }
        String rawDoc = NodeSupport.text(sourceDoc);
        if (rawDoc != null) {
            putIfAbsent(variables, code + "@" + rawDoc, value);
        }
    }

    private void putIfAbsent(Map<String, Object> variables, String key, Object value) {
        if (key != null && value != null) {
            variables.putIfAbsent(key, value);
        }
    }

    private Map<String, BizIndicator> loadIndicatorMetadata() {
        try {
            List<BizIndicator> indicators = indicatorMapper.selectList(
                    new LambdaQueryWrapper<BizIndicator>().eq(BizIndicator::getLevel, 2));
            Map<String, BizIndicator> map = new LinkedHashMap<>();
            if (indicators != null) {
                for (BizIndicator indicator : indicators) {
                    if (indicator.getCode() != null) {
                        map.put(indicator.getCode(), indicator);
                    }
                }
            }
            return map;
        } catch (RuntimeException e) {
            return Map.of();
        }
    }

    private DocCatalog loadCatalog() {
        DocCatalog catalog = new DocCatalog();
        DOC_ALIASES.forEach((name, code) -> catalog.aliases.put(normalize(name), code));
        try {
            List<SysDictItem> items = dictItemMapper.selectListWithTenantFallback(
                    new LambdaQueryWrapper<SysDictItem>()
                            .eq(SysDictItem::getTypeCode, DICT_RULE_VAR_DOC)
                            .eq(SysDictItem::getStatus, 1));
            if (items != null) {
                for (SysDictItem item : items) {
                    String code = NodeSupport.text(item.getCode());
                    String name = NodeSupport.text(item.getName());
                    if (code == null) {
                        continue;
                    }
                    catalog.codes.add(code.toUpperCase(Locale.ROOT));
                    if (name != null) {
                        catalog.aliases.put(normalize(name), code.toUpperCase(Locale.ROOT));
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // 字典不可用时使用内置兼容别名与分类映射。
        }
        return catalog;
    }

    private boolean isUnitCode(String code) {
        return code != null && code.toUpperCase(Locale.ROOT).startsWith("UNIT-");
    }

    private boolean hasValue(String value) {
        return value != null && !value.isBlank();
    }

    private String snakeToCamel(String value) {
        StringBuilder builder = new StringBuilder(value.length());
        boolean upperNext = false;
        for (char ch : value.toCharArray()) {
            if (ch == '_') {
                upperNext = true;
            } else if (upperNext) {
                builder.append(Character.toUpperCase(ch));
                upperNext = false;
            } else {
                builder.append(ch);
            }
        }
        return builder.toString();
    }

    private String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("[^\\p{IsAlphabetic}\\p{IsDigit}]", "")
                .toLowerCase(Locale.ROOT);
    }

    private record ResolvedIndicator(String value, String sourceDoc, String category, boolean corrected) {
    }

    private final class DocCatalog {
        private final Set<String> codes = new HashSet<>();
        private final Map<String, String> aliases = new LinkedHashMap<>();

        private String resolve(String sourceDoc, String category) {
            String normalized = normalize(sourceDoc);
            if (!normalized.isEmpty()) {
                if (codes.contains(normalized.toUpperCase(Locale.ROOT))) {
                    return normalized.toUpperCase(Locale.ROOT);
                }
                String exact = aliases.get(normalized);
                if (exact != null) {
                    return exact;
                }
                String bestAlias = null;
                for (Map.Entry<String, String> alias : aliases.entrySet()) {
                    if (alias.getKey().length() < 2 || !normalized.contains(alias.getKey())) {
                        continue;
                    }
                    if (bestAlias == null || alias.getKey().length() > bestAlias.length()) {
                        bestAlias = alias.getKey();
                    }
                }
                if (bestAlias != null) {
                    return aliases.get(bestAlias);
                }
            }
            return CATEGORY_DOC.get(category == null ? "" : category.trim().toUpperCase(Locale.ROOT));
        }
    }
}
