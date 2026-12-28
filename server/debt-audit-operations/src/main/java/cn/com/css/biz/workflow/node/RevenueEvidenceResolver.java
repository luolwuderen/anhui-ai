package cn.com.css.biz.workflow.node;

import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizProjectRevenueDetail;
import cn.com.css.biz.entity.BizRevenueBenchmark;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizProjectRevenueDetailMapper;
import cn.com.css.biz.mapper.BizRevenueBenchmarkMapper;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 23 类收入合理性统一证据解析。
 *
 * <p>每类收入使用项目分年度测算因子（单价、规模、人数/车次、出租率/周转率、月份等）
 * 与已生效的行业基准/历史均值/官方价格上限比对。基准库无数值时不生成 OK 变量，
 * 规则结论为“依据不足”，不内置或编造地区价格。</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RevenueEvidenceResolver {

    private static final String SUFFIX = "@REV";
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal MU_TO_SQM = new BigDecimal("666.6667");

    private final BizProjectRevenueDetailMapper revenueDetailMapper;
    private final BizRevenueBenchmarkMapper benchmarkMapper;
    private final BizProjectMapper projectMapper;
    private final SysParamMapper paramMapper;

    public record RevenueType(String index, String type, String name, String mode,
                              Integer defaultMonths, boolean historyBased, boolean specialApproval) {
    }

    private record Assessment(RevenueType type, BizProjectRevenueDetail detail,
                              BizRevenueBenchmark benchmark, Integer ok,
                              boolean invalidBasis, List<String> messages) {
    }

    public static final List<RevenueType> TYPES = List.of(
            new RevenueType("01", "TOLL", "通行费收入", "TOLL", null, false, false),
            new RevenueType("02", "SERVICE_AREA", "服务区收入", "HISTORY", null, true, false),
            new RevenueType("03", "PASSENGER", "客运收入", "PRICE_QUANTITY", null, false, false),
            new RevenueType("04", "FREIGHT", "货运收入", "PRICE_QUANTITY", null, false, false),
            new RevenueType("05", "TICKET", "票价收入", "PRICE_QUANTITY", null, false, false),
            new RevenueType("06", "PRESCHOOL_TUITION", "保教费收入", "PRICE_QUANTITY_MONTHS", 10, false, false),
            new RevenueType("07", "NURSERY_FEE", "保育费收入", "PRICE_QUANTITY_MONTHS", 10, false, false),
            new RevenueType("08", "KINDERGARTEN_ACCOMMODATION", "幼儿园住宿费收入", "PRICE_QUANTITY_MONTHS", 10, false, false),
            new RevenueType("09", "TUITION", "学费收入", "PRICE_QUANTITY", null, false, false),
            new RevenueType("10", "VOCATIONAL_ACCOMMODATION", "职业院校住宿费收入", "PRICE_QUANTITY", null, false, false),
            new RevenueType("11", "TRAINING", "培训费收入", "PRICE_QUANTITY", null, true, false),
            new RevenueType("12", "SCHOOL_ENTERPRISE", "校企合作收入", "PRICE_QUANTITY", null, true, false),
            new RevenueType("13", "OUTPATIENT", "门诊收入", "PRICE_QUANTITY", null, true, false),
            new RevenueType("14", "INPATIENT", "住院收入", "BED_USAGE", null, true, false),
            new RevenueType("15", "HEALTH_CHECKUP", "健康体检收入", "PRICE_QUANTITY", null, true, false),
            new RevenueType("16", "FACTORY_RENT", "厂房出租收入", "AREA_RENT", 12, false, false),
            new RevenueType("17", "WAREHOUSE_RENT", "仓库出租收入", "AREA_RENT", 12, false, false),
            new RevenueType("18", "OFFICE_RENT", "写字楼出租收入", "AREA_RENT", 12, false, false),
            new RevenueType("19", "PARKING", "停车场收入", "TURNOVER_DAILY", null, false, false),
            new RevenueType("20", "CHARGING", "充电桩收入", "CHARGING", null, false, false),
            new RevenueType("21", "ADVERTISING", "广告收入", "AREA_RENT", 12, false, false),
            new RevenueType("22", "LAND", "土地出让收入", "LAND", null, false, true),
            new RevenueType("23", "SUBSIDY", "财政补贴收入", "SUBSIDY", null, false, true)
    );

    public Map<String, Object> resolve(Long projectId) {
        Map<String, Object> vars = new LinkedHashMap<>();
        if (projectId == null) {
            return vars;
        }
        BizProject project = safeProject(projectId);
        List<BizProjectRevenueDetail> details = safeDetails(projectId);
        if (details.isEmpty()) {
            return vars;
        }
        List<BizRevenueBenchmark> benchmarks = safeBenchmarks();
        BigDecimal tolerance = decimalParam("review.revenue.calc_tolerance", new BigDecimal("0.05"));
        List<Assessment> assessments = new ArrayList<>();

        for (RevenueType type : TYPES) {
            List<BizProjectRevenueDetail> typeDetails = details.stream()
                    .filter(d -> type.type().equalsIgnoreCase(d.getIncomeType()))
                    .sorted(Comparator.comparing((BizProjectRevenueDetail d) ->
                                    d.getIncomeYear() == null ? "" : d.getIncomeYear())
                            .thenComparing(d -> d.getId() == null ? 0L : d.getId()))
                    .toList();
            if (typeDetails.isEmpty()) {
                continue;
            }
            vars.put("REV" + type.index() + "_PRESENT" + SUFFIX, 1);

            List<String> rowSummaries = new ArrayList<>();
            boolean anyFail = false;
            boolean allPass = true;
            for (BizProjectRevenueDetail detail : typeDetails) {
                List<String> messages = new ArrayList<>();
                BizRevenueBenchmark benchmark = findBenchmark(type, detail, benchmarks, project);
                Evaluator evaluator = new Evaluator(type, detail, benchmark, tolerance, project);
                Integer ok = evaluator.evaluate(messages);
                String rowLabel = revenueRowLabel(detail);
                rowSummaries.add(rowLabel + "：" + String.join("；", messages));
                assessments.add(new Assessment(type, detail, benchmark, ok,
                        evaluator.isInvalidBasis(), messages));
                if (Integer.valueOf(0).equals(ok)) {
                    anyFail = true;
                }
                if (!Integer.valueOf(1).equals(ok)) {
                    allPass = false;
                }
            }

            Integer aggregateOk;
            if (anyFail) {
                aggregateOk = 0;
            } else if (allPass) {
                aggregateOk = 1;
            } else {
                aggregateOk = null;
            }
            String keyPrefix = "REV" + type.index();
            if (aggregateOk != null) {
                vars.put(keyPrefix + "_OK" + SUFFIX, aggregateOk);
            }
            String detailText = String.join(" | ", rowSummaries);
            vars.put(keyPrefix + "_DETAIL" + SUFFIX, detailText);
            // RuleNodeHandler 根据 REV01_* 变量的序号查找 REV_DETAIL_01@REV。
            vars.put("REV_DETAIL_" + type.index() + SUFFIX, type.name() + "：" + detailText);
        }

        resolveMainRevenueRatio(assessments, vars);
        resolveBasisCompleteness(assessments, vars);
        resolveSpecialApproval(details, vars);
        resolveParameterLimits(assessments, vars);
        return vars;
    }

    private BizRevenueBenchmark findBenchmark(RevenueType type, BizProjectRevenueDetail detail,
                                              List<BizRevenueBenchmark> benchmarks, BizProject project) {
        String region = project == null ? null : project.getRegion();
        List<BizRevenueBenchmark> candidates = benchmarks.stream()
                .filter(b -> type.type().equalsIgnoreCase(b.getIncomeType()))
                .filter(b -> b.getDimensionCode() == null || b.getDimensionCode().isBlank()
                        || detail.getDimensionCode() == null
                        || b.getDimensionCode().equalsIgnoreCase(detail.getDimensionCode()))
                .toList();
        BizRevenueBenchmark global = null;
        for (BizRevenueBenchmark benchmark : candidates) {
            String regionCode = benchmark.getRegionCode();
            String regionName = benchmark.getRegionName();
            boolean regionMatch = region != null && (
                    (regionCode != null && region.contains(regionCode))
                            || (regionName != null && region.contains(regionName)));
            if (regionMatch) {
                return benchmark;
            }
            if (global == null && (regionCode == null || regionCode.isBlank() || "ALL".equalsIgnoreCase(regionCode))) {
                global = benchmark;
            }
        }
        return global != null ? global : candidates.stream().findFirst().orElse(null);
    }

    private BizProject safeProject(Long projectId) {
        try {
            return projectMapper.selectById(projectId);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private List<BizProjectRevenueDetail> safeDetails(Long projectId) {
        try {
            return revenueDetailMapper.selectList(new LambdaQueryWrapper<BizProjectRevenueDetail>()
                    .eq(BizProjectRevenueDetail::getProjectId, projectId)
                    .orderByDesc(BizProjectRevenueDetail::getIncomeYear)
                    .orderByDesc(BizProjectRevenueDetail::getId));
        } catch (RuntimeException e) {
            log.warn("读取项目收入测算明细失败 projectId={}: {}", projectId, e.toString());
            return List.of();
        }
    }

    private List<BizRevenueBenchmark> safeBenchmarks() {
        try {
            return benchmarkMapper.selectList(new LambdaQueryWrapper<BizRevenueBenchmark>()
                    .eq(BizRevenueBenchmark::getStatus, "ENABLED"));
        } catch (RuntimeException e) {
            log.warn("读取收入基准库失败: {}", e.toString());
            return List.of();
        }
    }

    /**
     * 主营收入占比：当前收入明细未维护“主营/其他”标识，先按同一年度汇总各细分类型，
     * 以年收入最大的收入大类占全部收入比例作为可执行的近似口径。
     */
    private void resolveMainRevenueRatio(List<Assessment> assessments, Map<String, Object> vars) {
        String targetYear = assessments.stream()
                .map(a -> a.detail().getIncomeYear())
                .filter(y -> !isBlank(y))
                .max(String::compareTo)
                .orElse(null);

        Map<String, BigDecimal> incomeByType = new LinkedHashMap<>();
        for (Assessment a : assessments) {
            BizProjectRevenueDetail detail = a.detail();
            BigDecimal income = detail.getAnnualIncome();
            if (income == null || income.signum() <= 0) {
                continue;
            }
            if (targetYear != null && !targetYear.equals(detail.getIncomeYear())) {
                continue;
            }
            incomeByType.merge(a.type().name(), income, BigDecimal::add);
        }
        if (incomeByType.isEmpty()) {
            return;
        }

        BigDecimal total = BigDecimal.ZERO;
        BigDecimal max = BigDecimal.ZERO;
        String mainType = null;
        for (Map.Entry<String, BigDecimal> entry : incomeByType.entrySet()) {
            BigDecimal income = entry.getValue();
            total = total.add(income);
            if (income.compareTo(max) > 0) {
                max = income;
                mainType = entry.getKey();
            }
        }
        if (total.signum() <= 0) {
            return;
        }
        BigDecimal ratio = max.divide(total, 6, RoundingMode.HALF_UP);
        BigDecimal threshold = decimalParam("review.revenue.main_ratio", new BigDecimal("0.80"));
        boolean ok = ratio.compareTo(threshold) >= 0;
        vars.put("REV_RATIO_READY" + SUFFIX, 1);
        vars.put("REV_RATIO_VALUE" + SUFFIX, ratio);
        vars.put("REV_RATIO_OK" + SUFFIX, ok ? 1 : 0);
        vars.put("REV_DETAIL_RATIO" + SUFFIX, (targetYear == null ? "" : targetYear + "年度")
                + "按收入大类汇总后，最大类型（" + nullToEmpty(mainType)
                + "）占比 " + percentText(ratio) + "%，阈值≥" + percentText(threshold)
                + "%；当前明细未维护主营/其他收入标识，结果为最大类占比口径");
    }

    /** 定价依据充分性聚合：明确无效依据判 FAIL；仅缺失依据类型/权威引用时保持依据不足。 */
    private void resolveBasisCompleteness(List<Assessment> assessments, Map<String, Object> vars) {
        List<String> invalid = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (Assessment a : assessments) {
            String label = a.type().name();
            if (a.invalidBasis()) {
                invalid.add(label);
            } else if (isBlank(a.detail().getPricingBasisType())) {
                missing.add(label);
            } else if ("FEASIBILITY_ONLY".equalsIgnoreCase(a.detail().getPricingBasisType())
                    && !Integer.valueOf(1).equals(a.detail().getAuthoritativeRef())) {
                invalid.add(label);
            }
        }
        if (!invalid.isEmpty()) {
            vars.put("REV_BASIS_READY" + SUFFIX, 1);
            vars.put("REV_BASIS_OK" + SUFFIX, 0);
            vars.put("REV_DETAIL_BASIS" + SUFFIX,
                    "仅可研来源且无权威引用/可信测算过程：" + String.join("、", invalid));
            return;
        }
        if (!missing.isEmpty()) {
            vars.put("REV_DETAIL_BASIS" + SUFFIX,
                    "缺少定价依据类型：" + String.join("、", missing));
            return;
        }
        vars.put("REV_BASIS_READY" + SUFFIX, 1);
        vars.put("REV_BASIS_OK" + SUFFIX, 1);
        vars.put("REV_DETAIL_BASIS" + SUFFIX, "全部已填报收入类型均维护定价依据；权威标准与基准数值以基准库为准");
    }

    /** 土地、财政补贴、股权分成等特别收入的批复/合同材料聚合；按年度和细分类型逐行检查。 */
    private void resolveSpecialApproval(List<BizProjectRevenueDetail> details, Map<String, Object> vars) {
        List<BizProjectRevenueDetail> special = details.stream()
                .filter(this::isSpecialRevenue)
                .toList();
        if (special.isEmpty()) {
            vars.put("REV_SPECIAL_APPLICABLE" + SUFFIX, 0);
            vars.put("REV_SPECIAL_READY" + SUFFIX, 1);
            vars.put("REV_SPECIAL_OK" + SUFFIX, 1);
            vars.put("REV_DETAIL_SPECIAL" + SUFFIX, "未填报土地出让、财政补贴或股权分成等特别收入，专项批复校验不适用");
            return;
        }

        List<String> invalid = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        List<String> passed = new ArrayList<>();
        for (BizProjectRevenueDetail detail : special) {
            String label = revenueRowLabel(detail);
            Integer status = detail.getSpecialApprovalStatus();
            String approvalRef = detail.getApprovalRef();
            if (Integer.valueOf(0).equals(status)) {
                invalid.add(label + "（批复/合同缺失或描述不符）");
            } else if (Integer.valueOf(1).equals(status) && !isBlank(approvalRef)) {
                passed.add(label);
            } else {
                missing.add(label);
            }
        }
        vars.put("REV_SPECIAL_APPLICABLE" + SUFFIX, 1);
        if (!invalid.isEmpty()) {
            vars.put("REV_SPECIAL_READY" + SUFFIX, 1);
            vars.put("REV_SPECIAL_OK" + SUFFIX, 0);
            vars.put("REV_DETAIL_SPECIAL" + SUFFIX, String.join("；", invalid));
            return;
        }
        if (!missing.isEmpty()) {
            vars.put("REV_DETAIL_SPECIAL" + SUFFIX,
                    "缺少主管部门批复/签约单位合同或批复文号：" + String.join("、", missing));
            return;
        }
        vars.put("REV_SPECIAL_READY" + SUFFIX, 1);
        vars.put("REV_SPECIAL_OK" + SUFFIX, 1);
        vars.put("REV_DETAIL_SPECIAL" + SUFFIX, "特别收入均登记批复/合同依据：" + String.join("、", passed));
    }

    private boolean isSpecialRevenue(BizProjectRevenueDetail detail) {
        String type = detail.getIncomeType();
        if (!isBlank(type)) {
            String normalized = type.trim().toUpperCase(java.util.Locale.ROOT);
            if (List.of("LAND", "SUBSIDY", "EQUITY_SHARE").contains(normalized)) {
                return true;
            }
        }
        return detail.getSpecialApprovalStatus() != null || !isBlank(detail.getApprovalRef());
    }

    private String revenueRowLabel(BizProjectRevenueDetail detail) {
        String type = detail.getIncomeType();
        String name = TYPES.stream()
                .filter(t -> t.type().equalsIgnoreCase(type))
                .map(RevenueType::name)
                .findFirst()
                .orElse(isBlank(type) ? "未命名收入" : type);
        List<String> suffix = new ArrayList<>();
        if (!isBlank(detail.getIncomeYear())) {
            suffix.add(detail.getIncomeYear() + "年");
        }
        if (!isBlank(detail.getDimensionCode())) {
            suffix.add(detail.getDimensionCode());
        }
        return suffix.isEmpty() ? name : name + "（" + String.join("·", suffix) + "）";
    }

    /** 使用率、单价、比例挂钩公式等参数依据与上限聚合。 */
    private void resolveParameterLimits(List<Assessment> assessments, Map<String, Object> vars) {
        List<String> violations = new ArrayList<>();
        List<String> missingEvidence = new ArrayList<>();
        int parameterCount = 0;
        for (Assessment a : assessments) {
            BizProjectRevenueDetail d = a.detail();
            boolean linked = d.getCalcNote() != null
                    && (d.getCalcNote().contains("比例") || d.getCalcNote().contains("%")
                    || d.getCalcNote().contains("挂钩") || d.getCalcNote().contains("乘以"));
            boolean hasParameter = d.getUsageRate() != null || d.getUnitPrice() != null || linked;
            if (!hasParameter) {
                continue;
            }
            parameterCount++;
            boolean numericBenchmark = a.benchmark() != null
                    && (a.benchmark().getRateUpperLimit() != null
                    || a.benchmark().getPriceUpperLimit() != null
                    || a.benchmark().getGrowthLimit() != null);
            boolean authoritative = Integer.valueOf(1).equals(d.getAuthoritativeRef());
            if (linked && !authoritative && !numericBenchmark) {
                violations.add(a.type().name() + "存在比例/挂钩测算但缺少明确依据");
            }
            if (d.getUsageRate() != null && a.benchmark() != null
                    && a.benchmark().getRateUpperLimit() != null) {
                BigDecimal rate = percentOf(d.getUsageRate());
                if (rate.compareTo(a.benchmark().getRateUpperLimit()) > 0) {
                    violations.add(a.type().name() + "使用率 " + rate.stripTrailingZeros().toPlainString()
                            + "% 超过上限 " + a.benchmark().getRateUpperLimit().stripTrailingZeros().toPlainString() + "%");
                }
            }
            if (!authoritative && !numericBenchmark) {
                missingEvidence.add(a.type().name());
            }
        }
        if (parameterCount == 0) {
            vars.put("REV_PARAM_APPLICABLE" + SUFFIX, 0);
            vars.put("REV_DETAIL_PARAM" + SUFFIX, "未识别到使用率、增长率、单价或比例挂钩参数");
            return;
        }
        vars.put("REV_PARAM_APPLICABLE" + SUFFIX, 1);
        if (!violations.isEmpty()) {
            vars.put("REV_PARAM_READY" + SUFFIX, 1);
            vars.put("REV_PARAM_OK" + SUFFIX, 0);
            vars.put("REV_DETAIL_PARAM" + SUFFIX, String.join("；", violations));
            return;
        }
        if (!missingEvidence.isEmpty()) {
            vars.put("REV_DETAIL_PARAM" + SUFFIX,
                    "参数上限、增长率或挂钩关系缺少基准/权威引用：" + String.join("、", missingEvidence));
            return;
        }
        vars.put("REV_PARAM_READY" + SUFFIX, 1);
        vars.put("REV_PARAM_OK" + SUFFIX, 1);
        vars.put("REV_DETAIL_PARAM" + SUFFIX, "使用率、单价及挂钩参数均有基准或权威依据，未发现超上限");
    }

    private static BigDecimal percentOf(BigDecimal value) {
        if (value == null) {
            return null;
        }
        return value.compareTo(BigDecimal.ONE) <= 0 ? value.multiply(HUNDRED) : value;
    }

    private static String percentText(BigDecimal ratio) {
        return ratio.multiply(HUNDRED).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private BigDecimal decimalParam(String key, BigDecimal fallback) {
        try {
            List<SysParam> rows = paramMapper.selectParams(List.of(key));
            if (rows != null && !rows.isEmpty()) {
                String value = rows.get(0).getParamValue();
                if (value == null || value.isBlank()) {
                    value = rows.get(0).getDefaultValue();
                }
                if (value != null && !value.isBlank()) {
                    return new BigDecimal(value.replaceAll("[^0-9.\\-]", ""));
                }
            }
        } catch (RuntimeException ignored) {
            // 使用代码默认容差。
        }
        return fallback;
    }

    private static final class Evaluator {
        private final RevenueType type;
        private final BizProjectRevenueDetail d;
        private final BizRevenueBenchmark b;
        private final BigDecimal tolerance;
        private final BizProject project;

        private Evaluator(RevenueType type, BizProjectRevenueDetail d, BizRevenueBenchmark b,
                          BigDecimal tolerance, BizProject project) {
            this.type = type;
            this.d = d;
            this.b = b;
            this.tolerance = tolerance;
            this.project = project;
        }

        private boolean invalidBasis;

        private boolean isInvalidBasis() {
            return invalidBasis;
        }

        private Integer evaluate(List<String> messages) {
            if ("SUBSIDY".equals(type.type())) {
                return evaluateSubsidy(messages);
            }
            if ("LAND".equals(type.type())) {
                return evaluateLand(messages);
            }

            boolean enoughBasis = evaluateBasis(messages);
            if (!enoughBasis) {
                // 依据被明确否定属于不通过；仅缺依据类型才是依据不足。
                return invalidBasis ? 0 : null;
            }

            // 即使其他测算因子缺失，只要已有数据明确超过基准，也应直接判不通过。
            Boolean priceOk = evaluatePriceLimit(messages);
            Boolean rateOk = evaluateRateLimit(messages);
            Integer months = d.getServiceMonths() != null ? d.getServiceMonths() : type.defaultMonths();
            Boolean monthsOk = evaluateMonthsLimit(months, messages);
            if (Boolean.FALSE.equals(priceOk) || Boolean.FALSE.equals(rateOk) || Boolean.FALSE.equals(monthsOk)) {
                return 0;
            }

            boolean enoughFactors = evaluateFactors(messages);
            boolean benchmarkReady = evaluateBenchmarkPresence(messages);
            if (!enoughFactors || !benchmarkReady) {
                return null;
            }

            Boolean incomeOk = type.historyBased()
                    ? evaluateHistoryIncome(messages)
                    : evaluateCalculatedIncome(messages, months);
            if (incomeOk == null) {
                return null;
            }
            return Boolean.TRUE.equals(incomeOk)
                    && !Boolean.FALSE.equals(priceOk)
                    && !Boolean.FALSE.equals(rateOk)
                    && !Boolean.FALSE.equals(monthsOk) ? 1 : 0;
        }

        private Boolean evaluatePriceLimit(List<String> messages) {
            if (b == null || b.getPriceUpperLimit() == null || d.getUnitPrice() == null) {
                return null;
            }
            boolean priceOk = d.getUnitPrice().compareTo(b.getPriceUpperLimit()) <= 0;
            messages.add(priceOk ? "单价未超上限"
                    : "单价 " + d.getUnitPrice() + " 超过基准上限 " + b.getPriceUpperLimit());
            return priceOk;
        }

        private Boolean evaluateRateLimit(List<String> messages) {
            if (b == null || b.getRateUpperLimit() == null || d.getUsageRate() == null) {
                return null;
            }
            BigDecimal ratePercent = percent(d.getUsageRate());
            boolean rateOk = ratePercent.compareTo(b.getRateUpperLimit()) <= 0;
            messages.add(rateOk ? "使用率/出租率未超上限"
                    : "使用率 " + ratePercent + "% 超过上限 " + b.getRateUpperLimit() + "%");
            return rateOk;
        }

        private Boolean evaluateMonthsLimit(Integer months, List<String> messages) {
            if (b == null) {
                return null;
            }
            BigDecimal monthsMax = b.getMonthsMax() != null ? b.getMonthsMax()
                    : (type.defaultMonths() == null ? null : BigDecimal.valueOf(type.defaultMonths()));
            if (months == null || monthsMax == null) {
                return null;
            }
            boolean monthsOk = BigDecimal.valueOf(months).compareTo(monthsMax) <= 0;
            messages.add(monthsOk ? "计费月份符合限制"
                    : "计费月份 " + months + " 超过 " + monthsMax + " 个月");
            return monthsOk;
        }

        private boolean evaluateBasis(List<String> messages) {
            String basis = d.getPricingBasisType();
            if (basis == null || basis.isBlank()) {
                messages.add("缺少收入测算依据类型");
                return false;
            }
            if ("FEASIBILITY_ONLY".equalsIgnoreCase(basis) && !Integer.valueOf(1).equals(d.getAuthoritativeRef())) {
                invalidBasis = true;
                messages.add("仅引用可研报告且未引用权威标准或可信测算过程，按无有效依据处理");
                return false;
            }
            messages.add("测算依据：" + basisLabel(basis));
            return true;
        }

        private boolean evaluateFactors(List<String> messages) {
            List<String> missing = new ArrayList<>();
            String mode = type.mode();
            if (needsPrice() && d.getUnitPrice() == null) {
                missing.add("单价");
            }
            switch (mode) {
                case "PRICE_QUANTITY", "PRICE_QUANTITY_MONTHS" -> {
                    if (d.getQuantity() == null) missing.add("人数/数量");
                }
                case "AREA_RENT" -> {
                    if (d.getScaleAmount() == null) missing.add("面积/数量");
                    if (d.getUsageRate() == null) missing.add("出租率");
                }
                case "BED_USAGE" -> {
                    if (d.getScaleAmount() == null) missing.add("床位/规模");
                    if (d.getUsageRate() == null) missing.add("床位使用率");
                }
                case "TURNOVER_DAILY" -> {
                    if (d.getScaleAmount() == null) missing.add("车位数量");
                    if (d.getTurnoverCount() == null) missing.add("周转率");
                }
                case "CHARGING" -> {
                    if (d.getScaleAmount() == null) missing.add("充电桩数量");
                    if (d.getUnitConsumption() == null) missing.add("单车次电量");
                    if (d.getTurnoverCount() == null) missing.add("周转率/服务次数");
                }
                case "TOLL" -> {
                    if (d.getScaleAmount() == null) missing.add("收费里程");
                    if (d.getQuantity() == null) missing.add("通行量/车公里");
                }
                default -> {
                }
            }
            if (d.getAnnualIncome() == null) {
                missing.add("申报年收入");
            }
            if (!missing.isEmpty()) {
                messages.add("缺少测算因子：" + String.join("、", missing));
                return false;
            }
            return true;
        }

        private boolean evaluateBenchmarkPresence(List<String> messages) {
            if (b == null) {
                messages.add("基准库无该收入类型的已生效地区标准/历史均值");
                return false;
            }
            boolean numeric = b.getPriceUpperLimit() != null
                    || b.getRateUpperLimit() != null
                    || b.getHistoricalAvgIncome() != null
                    || b.getIncomeUpperLimit() != null
                    || (b.getBaseFee() != null && b.getRatePerUnit() != null);
            if (!numeric) {
                messages.add("基准来源已登记但无数值标准：" + nullSafe(b.getSourceName()));
                return false;
            }
            return true;
        }

        private Boolean evaluateHistoryIncome(List<String> messages) {
            BigDecimal base = firstNonNull(d.getHistoryIncome(), b.getHistoricalAvgIncome());
            if (base == null) {
                messages.add("缺少近3年历史收入或同地区均值");
                return null;
            }
            BigDecimal limit = b.getIncomeUpperLimit();
            if (limit == null && b.getGrowthLimit() != null) {
                limit = base.multiply(BigDecimal.ONE.add(
                        b.getGrowthLimit().compareTo(BigDecimal.ONE) <= 0 ? b.getGrowthLimit() : BigDecimal.ZERO));
            }
            if (limit == null) {
                messages.add("历史基准缺少收入上限或增长率参数，无法完成比较");
                return null;
            }
            boolean ok = d.getAnnualIncome().compareTo(limit) <= 0;
            messages.add(ok ? "测算收入未超过历史/增长基准"
                    : "测算收入 " + d.getAnnualIncome() + " 超过历史可比上限 " + limit);
            return ok;
        }

        private Boolean evaluateCalculatedIncome(List<String> messages, Integer months) {
            if (d.getCalcNote() == null || d.getCalcNote().isBlank()) {
                messages.add("缺少测算公式/单位说明，无法校验年收入计算过程");
                return null;
            }
            BigDecimal calculated = calculate(months);
            if (calculated == null) {
                messages.add("按标准公式计算所需因子不足或单位无法识别");
                return null;
            }
            if (unitPriceInYuan()) {
                calculated = calculated.divide(new BigDecimal("10000"), 4, RoundingMode.HALF_UP);
            }
            if (d.getAnnualIncome() == null) {
                return null;
            }
            BigDecimal diffRate = d.getAnnualIncome().subtract(calculated).abs()
                    .divide(calculated.max(BigDecimal.ONE), 6, RoundingMode.HALF_UP);
            boolean calcOk = diffRate.compareTo(tolerance) <= 0;
            messages.add("公式测算值 " + calculated.setScale(2, RoundingMode.HALF_UP)
                    + "，申报年收入 " + d.getAnnualIncome()
                    + "，偏差 " + diffRate.multiply(HUNDRED).setScale(2, RoundingMode.HALF_UP) + "%"
                    + (calcOk ? "，在容差内" : "，超出容差 " + tolerance.multiply(HUNDRED) + "%"));
            if (b.getIncomeUpperLimit() != null
                    && d.getAnnualIncome().compareTo(b.getIncomeUpperLimit()) > 0) {
                messages.add("申报收入超过基准收入上限 " + b.getIncomeUpperLimit());
                calcOk = false;
            }
            return calcOk;
        }

        private BigDecimal calculate(Integer months) {
            String mode = type.mode();
            BigDecimal price = d.getUnitPrice();
            return switch (mode) {
                case "PRICE_QUANTITY" -> multiply(price, d.getQuantity());
                case "PRICE_QUANTITY_MONTHS" -> months == null ? null
                        : multiply(price, d.getQuantity(), BigDecimal.valueOf(months));
                case "AREA_RENT" -> {
                    int period = months != null ? months : 12;
                    BigDecimal rate = ratio(d.getUsageRate());
                    yield multiply(price, d.getScaleAmount(), BigDecimal.valueOf(period), rate);
                }
                case "BED_USAGE" -> {
                    int days = d.getOperatingDays() != null ? d.getOperatingDays() : 365;
                    yield multiply(price, d.getScaleAmount(), ratio(d.getUsageRate()), BigDecimal.valueOf(days));
                }
                case "TURNOVER_DAILY" -> {
                    int days = d.getOperatingDays() != null ? d.getOperatingDays() : 365;
                    yield multiply(price, d.getScaleAmount(), d.getTurnoverCount(), BigDecimal.valueOf(days));
                }
                case "CHARGING" -> multiply(price, d.getUnitConsumption(), d.getScaleAmount(),
                        d.getTurnoverCount());
                case "TOLL" -> {
                    if (b != null && b.getBaseFee() != null && b.getRatePerUnit() != null
                            && d.getScaleAmount() != null) {
                        BigDecimal standardPrice = b.getBaseFee()
                                .add(b.getRatePerUnit().multiply(d.getScaleAmount()));
                        yield multiply(standardPrice, d.getQuantity());
                    }
                    yield multiply(price, d.getQuantity());
                }
                default -> null;
            };
        }

        private Integer evaluateLand(List<String> messages) {
            Integer approval = d.getSpecialApprovalStatus();
            if (approval == null) {
                messages.add("缺少自规局可出让/转让证明状态");
                return null;
            }
            if (approval == 0) {
                messages.add("未取得自规局可出让转让证明或内容不符");
                return 0;
            }
            if (d.getUnitPrice() == null || d.getScaleAmount() == null) {
                messages.add("缺少土地单价或出让面积");
                return null;
            }
            if (b == null || b.getPriceUpperLimit() == null) {
                messages.add("基准库缺少同地区同类型土地交易单价");
                return null;
            }
            BigDecimal area = convertAreaToMu(d.getScaleAmount(), d.getCalcNote());
            BigDecimal standardIncome = d.getUnitPrice().multiply(area);
            if (unitPriceInYuan()) {
                standardIncome = standardIncome.divide(new BigDecimal("10000"), 4, RoundingMode.HALF_UP);
            }
            boolean priceOk = d.getUnitPrice().compareTo(b.getPriceUpperLimit()) <= 0;
            boolean incomeOk = d.getAnnualIncome() == null
                    || d.getAnnualIncome().subtract(standardIncome).abs()
                    .divide(standardIncome.max(BigDecimal.ONE), 6, RoundingMode.HALF_UP)
                    .compareTo(tolerance) <= 0;
            messages.add("折算面积 " + area.setScale(2, RoundingMode.HALF_UP) + " 亩；基准单价上限 "
                    + b.getPriceUpperLimit() + "；测算出让收入 " + standardIncome.setScale(2, RoundingMode.HALF_UP));
            return priceOk && incomeOk ? 1 : 0;
        }

        private Integer evaluateSubsidy(List<String> messages) {
            Integer approval = d.getSpecialApprovalStatus();
            if (approval == null) {
                messages.add("缺少财政补贴分年明细及盖章状态");
                return null;
            }
            if (approval == 0 || !Integer.valueOf(1).equals(d.getAuthoritativeRef())) {
                messages.add("财政补贴分年明细缺失、未盖章或来源无效");
                return 0;
            }
            if (d.getAnnualIncome() == null) {
                messages.add("缺少实施方案/一案两书披露的年度补贴收入");
                return null;
            }
            BigDecimal approved = d.getApprovedAmount() != null ? d.getApprovedAmount() : d.getHistoryIncome();
            if (approved == null) {
                messages.add("缺少盖章财政分年补贴金额，无法核对一致性");
                return null;
            }
            BigDecimal diff = d.getAnnualIncome().subtract(approved).abs();
            boolean ok = diff.compareTo(BigDecimal.ONE) <= 0
                    || diff.divide(approved.max(BigDecimal.ONE), 6, RoundingMode.HALF_UP)
                    .compareTo(tolerance) <= 0;
            messages.add(ok ? "申报补贴与盖章分年明细一致"
                    : "申报补贴 " + d.getAnnualIncome() + " 与财政明细 " + approved + " 不一致");
            return ok ? 1 : 0;
        }

        private boolean needsPrice() {
            return !"SUBSIDY".equals(type.type()) && !"SERVICE_AREA".equals(type.type());
        }

        private boolean unitPriceInYuan() {
            String unit = d.getPriceUnit();
            if (unit == null || unit.isBlank()) {
                unit = b == null ? null : b.getPriceUnit();
            }
            return unit != null && unit.contains("元") && !unit.contains("万元");
        }

        private BigDecimal convertAreaToMu(BigDecimal area, String unitNote) {
            if (unitNote != null && (unitNote.contains("平方米") || unitNote.contains("㎡") || unitNote.contains("平米"))) {
                return area.divide(MU_TO_SQM, 4, RoundingMode.HALF_UP);
            }
            if (unitNote != null && unitNote.contains("公顷")) {
                return area.multiply(BigDecimal.valueOf(15));
            }
            return area;
        }

        private BigDecimal ratio(BigDecimal value) {
            if (value == null) {
                return null;
            }
            return value.compareTo(BigDecimal.ONE) > 0 ? value.divide(HUNDRED, 6, RoundingMode.HALF_UP) : value;
        }

        private BigDecimal percent(BigDecimal value) {
            if (value == null) {
                return null;
            }
            return value.compareTo(BigDecimal.ONE) <= 0 ? value.multiply(HUNDRED) : value;
        }

        private BigDecimal multiply(BigDecimal... values) {
            BigDecimal result = BigDecimal.ONE;
            for (BigDecimal value : values) {
                if (value == null) {
                    return null;
                }
                result = result.multiply(value);
            }
            return result;
        }

        private BigDecimal firstNonNull(BigDecimal... values) {
            for (BigDecimal value : values) {
                if (value != null) {
                    return value;
                }
            }
            return null;
        }

        private String basisLabel(String type) {
            if (type == null) {
                return "未填写";
            }
            return switch (type.toUpperCase()) {
                case "OFFICIAL_PRICE" -> "官方定价文件";
                case "CONTRACT" -> "合同/协议";
                case "HISTORY" -> "历史财务/运营数据";
                case "MARKET_LISTING" -> "公开市场挂牌/中标价格";
                case "APPROVAL" -> "主管部门批复/证明";
                case "FEASIBILITY_ONLY" -> "仅可研报告";
                default -> type;
            };
        }

        private String nullSafe(String value) {
            return value == null ? "" : value;
        }
    }
}
