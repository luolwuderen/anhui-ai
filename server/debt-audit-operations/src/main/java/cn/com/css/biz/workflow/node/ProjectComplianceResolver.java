package cn.com.css.biz.workflow.node;

import cn.com.css.biz.entity.BizParseTask;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizProjectApproval;
import cn.com.css.biz.entity.BizProjectArchive;
import cn.com.css.biz.entity.BizProjectDeclare;
import cn.com.css.biz.entity.BizProjectFile;
import cn.com.css.biz.mapper.BizParseTaskMapper;
import cn.com.css.biz.mapper.BizProjectApprovalMapper;
import cn.com.css.biz.mapper.BizProjectArchiveMapper;
import cn.com.css.biz.mapper.BizProjectDeclareMapper;
import cn.com.css.biz.mapper.BizProjectFileMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 第二批项目合规变量解析：投向禁限、状态日期、成熟度附件、建设内容完整性和申报金额。
 * 所有结论只来自系统项目/档案/手续/材料登记和真实解析文本；数据缺失时不下发 OK 变量，
 * 由规则引擎输出“依据不足”，不把未维护的数据默认成合规。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ProjectComplianceResolver {

    private static final String SUFFIX = "@UNIT";
    private static final Pattern AMOUNT_PATTERN = Pattern.compile("[-+]?\\d[\\d,]*(?:\\.\\d+)?");
    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("yyyy-MM-dd"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd"),
            DateTimeFormatter.ofPattern("yyyy.MM.dd"),
            DateTimeFormatter.ofPattern("yyyy年M月d日"),
            DateTimeFormatter.ofPattern("yyyy-MM"),
            DateTimeFormatter.ofPattern("yyyy/MM"),
            DateTimeFormatter.ofPattern("yyyy年M月")
    );

    private final BizProjectMapper projectMapper;
    private final BizProjectArchiveMapper archiveMapper;
    private final BizProjectApprovalMapper approvalMapper;
    private final BizProjectFileMapper fileMapper;
    private final BizProjectDeclareMapper declareMapper;
    private final BizParseTaskMapper parseTaskMapper;
    private final SysParamMapper paramMapper;
    private final ObjectMapper objectMapper;

    public Map<String, Object> resolve(Long projectId) {
        Map<String, Object> vars = new LinkedHashMap<>();
        if (projectId == null) {
            return vars;
        }
        BizProject project = projectMapper.selectById(projectId);
        if (project == null) {
            return vars;
        }
        BizProjectArchive archive = safeArchive(projectId);
        List<BizProjectApproval> approvals = safeApprovals(projectId);
        List<BizProjectFile> files = safeFiles(projectId);
        String implementationText = latestImplementationText(projectId);
        Params params = Params.load(paramMapper);

        resolveDirection(project, implementationText, params, vars);
        resolveStatus(project, archive, vars);
        resolveMaturity(project, archive, approvals, files, implementationText, vars);
        resolveContent(implementationText, params, vars);
        resolveParties(implementationText, vars);
        resolvePerformance(implementationText, files, vars);
        resolveFundUsage(archive, params, vars);
        resolveDeclareAmount(projectId, project, vars, params);
        resolveCapital(project, archive, params, vars);
        return vars;
    }

    private void resolveDirection(BizProject project, String text, Params params,
                                  Map<String, Object> vars) {
        String source = joinText(project.getFundField(), project.getProjectType(),
                project.getProjectName(), text);
        if (!hasText(text) && !hasText(project.getFundField()) && !hasText(project.getProjectType())) {
            return;
        }
        List<String> hits = new ArrayList<>();
        for (String keyword : params.keywords("review.compliance.forbidden_keywords",
                "楼堂馆所,形象工程,政绩工程,商业性房地产开发,主题公园,仿古商业街,高尔夫球场")) {
            if (source.contains(keyword)) {
                hits.add(keyword);
            }
        }
        vars.put("CMP_DIRECTION_READY" + SUFFIX, 1);
        vars.put("CMP_FORBIDDEN_HIT_COUNT" + SUFFIX, hits.size());
        vars.put("CMP_DIRECTION_OK" + SUFFIX, hits.isEmpty() ? 1 : 0);
        vars.put("CMP_DIRECTION_HITS" + SUFFIX, String.join("、", hits));
        vars.put("CMP_DETAIL_DIRECTION" + SUFFIX, hits.isEmpty()
                ? "投向字段、项目名称及实施方案文本未命中禁限类关键词"
                : "命中禁限类关键词：" + String.join("、", hits));
    }

    private void resolveStatus(BizProject project, BizProjectArchive archive,
                               Map<String, Object> vars) {
        String statusText = archive == null ? null : archive.getBuildStatus();
        String startDateText = archive == null ? null : archive.getStartDate();
        String finishDateText = archive == null ? null : archive.getPlanFinishDate();
        if (!hasText(statusText)) {
            return;
        }
        StatusKind status = classifyStatus(statusText);
        LocalDate startDate = parseDate(startDateText);
        LocalDate finishDate = parseDate(finishDateText);
        LocalDate today = LocalDate.now();

        List<String> detail = new ArrayList<>();
        detail.add("建设状态：" + statusText);
        boolean enough = true;
        boolean ok = true;

        if (status == StatusKind.COMPLETED) {
            // 文档明确“项目状态为已竣工/已完工时，直接判定不合理”。
            ok = false;
            detail.add("系统状态显示已竣工或已完工，按规则不得作为新建/续建专项债项目申报");
        } else if (status == StatusKind.NOT_STARTED) {
            if (startDate == null) {
                enough = false;
                detail.add("缺少可解析的计划开工日期");
            } else {
                // 严格落地文档字面口径：未开工时计划开工日期不晚于当前日期判合理。
                boolean dateOk = !startDate.isAfter(today);
                ok &= dateOk;
                detail.add("计划开工日期 " + startDate + (dateOk ? " 不晚于" : " 晚于") + " 当前日期");
            }
        } else if (status == StatusKind.STARTED) {
            if (startDate == null) {
                enough = false;
                detail.add("缺少可解析的实际开工日期");
            } else {
                boolean dateOk = startDate.isBefore(today);
                ok &= dateOk;
                detail.add("开工日期 " + startDate + (dateOk ? " 早于" : " 不早于") + " 当前日期");
            }
        } else {
            enough = false;
            detail.add("建设状态无法识别为未开工、在建或竣工");
        }

        if (finishDateText != null) {
            if (finishDate == null) {
                enough = false;
                detail.add("计划竣工日期格式无法解析：" + finishDateText);
            } else {
                // 文档明确为“大于当前月份才合理；小于或等于当前月份均不合理”。
                boolean futureOk = YearMonth.from(finishDate).isAfter(YearMonth.from(today));
                ok &= futureOk;
                detail.add("计划竣工日期 " + finishDate + (futureOk ? " 晚于" : " 未晚于（含当月）") + " 当前月份");
            }
        } else {
            enough = false;
            detail.add("缺少计划竣工日期");
        }

        vars.put("CMP_STATUS_TEXT" + SUFFIX, statusText);
        vars.put("CMP_STATUS_DETAIL" + SUFFIX, String.join("；", detail));
        if (enough) {
            vars.put("CMP_STATUS_READY" + SUFFIX, 1);
            vars.put("CMP_STATUS_OK" + SUFFIX, ok ? 1 : 0);
        }
        vars.put("CMP_DETAIL_STATUS" + SUFFIX, String.join("；", detail));
    }

    private void resolveMaturity(BizProject project, BizProjectArchive archive,
                                 List<BizProjectApproval> approvals, List<BizProjectFile> files,
                                 String implementationText, Map<String, Object> vars) {
        StatusKind status = archive == null ? StatusKind.UNKNOWN : classifyStatus(archive.getBuildStatus());
        if (approvals.isEmpty() && files.isEmpty()) {
            return;
        }
        List<String> names = new ArrayList<>();
        approvals.stream().map(BizProjectApproval::getItemName).filter(this::hasText).forEach(names::add);
        files.stream().filter(f -> Integer.valueOf(1).equals(f.getUploadedFlag()))
                .map(BizProjectFile::getFileName).filter(this::hasText).forEach(names::add);
        String allNames = String.join("、", names);

        boolean approval = containsAny(allNames, "可行性研究报告批复", "可研批复", "立项批复", "项目建议书批复");
        boolean land = containsAny(allNames, "用地预审", "建设用地规划许可", "国有土地", "不动产权", "用地批准");
        boolean env = containsAny(allNames, "环境影响评价", "环评批复", "环评报告");
        boolean construction = containsAny(allNames, "建设工程规划许可", "施工许可", "中标通知", "施工合同");
        boolean performanceBasis = implementationText != null
                && containsAny(implementationText, "事前绩效评估", "绩效目标", "绩效评价");

        List<String> missing = new ArrayList<>();
        if (!approval) missing.add("立项/可研批复");
        if (!land) missing.add("用地或许可材料");
        if (!env) missing.add("环评材料");
        if (!performanceBasis) missing.add("实施方案绩效依据章节");
        if (status == StatusKind.STARTED && !construction) {
            missing.add("规划/施工许可、中标或合同材料");
        }

        vars.put("CMP_MATURITY_EVIDENCE_COUNT" + SUFFIX, names.size());
        vars.put("CMP_MATURITY_MISSING" + SUFFIX, String.join("、", missing));
        vars.put("CMP_DETAIL_MATURITY" + SUFFIX, missing.isEmpty()
                ? "立项、用地、环评、绩效依据及建设阶段所需合同/许可材料齐备"
                : "缺少或未识别：" + String.join("、", missing));
        // 材料/手续数据源存在时，缺项属于确定性不通过；数据源完全不存在已在前面 return（依据不足）。
        vars.put("CMP_MATURITY_READY" + SUFFIX, 1);
        vars.put("CMP_MATURITY_OK" + SUFFIX, missing.isEmpty() ? 1 : 0);
    }

    private void resolveContent(String text, Params params, Map<String, Object> vars) {
        if (!hasText(text)) {
            return;
        }
        String constructionSection = extractSection(text,
                List.of("建设内容", "建设规模", "项目建设内容", "主要建设内容"));
        int minLength = params.integer("review.content.min_length", 50);
        double maxDuplicateRatio = params.decimal("review.content.max_duplicate_ratio",
                new BigDecimal("0.30")).doubleValue();
        int sectionLength = compact(constructionSection).length();
        double duplicateRatio = duplicateParagraphRatio(constructionSection);

        Map<String, Boolean> chapters = new LinkedHashMap<>();
        chapters.put("事前绩效评估/绩效目标", containsAny(text, "事前绩效评估", "绩效目标", "绩效评价"));
        chapters.put("资产权属", containsAny(text, "资产权属", "产权归属", "资产归属"));
        chapters.put("收入归集", containsAny(text, "收入归集", "收入上缴", "收支管理", "归集账户"));
        chapters.put("主管部门职责", containsAny(text, "主管部门职责", "部门职责", "管理职责"));

        List<String> missingChapters = chapters.entrySet().stream()
                .filter(e -> !Boolean.TRUE.equals(e.getValue()))
                .map(Map.Entry::getKey).toList();
        List<String> problems = new ArrayList<>();
        if (sectionLength < minLength) {
            problems.add("建设内容章节字数不足" + minLength + "字（当前约" + sectionLength + "字）");
        }
        if (duplicateRatio > maxDuplicateRatio) {
            problems.add(String.format(Locale.ROOT, "段落重复率%.0f%%超过阈值%.0f%%",
                    duplicateRatio * 100, maxDuplicateRatio * 100));
        }
        if (!missingChapters.isEmpty()) {
            problems.add("缺少章节或关键字：" + String.join("、", missingChapters));
        }

        vars.put("CMP_CONTENT_READY" + SUFFIX, 1);
        vars.put("CMP_CONTENT_LENGTH" + SUFFIX, sectionLength);
        vars.put("CMP_CONTENT_DUPLICATE_RATIO" + SUFFIX,
                BigDecimal.valueOf(duplicateRatio).setScale(4, java.math.RoundingMode.HALF_UP));
        vars.put("CMP_CONTENT_OK" + SUFFIX, problems.isEmpty() ? 1 : 0);
        vars.put("CMP_DETAIL_CONTENT" + SUFFIX, problems.isEmpty()
                ? "建设内容篇幅、重复率和必备管理章节检查通过"
                : String.join("；", problems));
    }

    /** 参建各方责任：仅基于真实实施方案文本中的责任主体与职责事项关键词判断。 */
    private void resolveParties(String text, Map<String, Object> vars) {
        if (!hasText(text)) {
            return;
        }
        Map<String, String[]> parties = new LinkedHashMap<>();
        parties.put("财政部门", new String[]{"财政部门", "财政局"});
        parties.put("项目主管部门", new String[]{"项目主管部门", "主管部门", "行业主管部门"});
        parties.put("项目单位", new String[]{"项目单位", "建设单位", "发行人"});
        List<String> missingParties = parties.entrySet().stream()
                .filter(e -> !containsAny(text, e.getValue()))
                .map(Map.Entry::getKey)
                .toList();

        Map<String, String[]> duties = new LinkedHashMap<>();
        duties.put("债券发行", new String[]{"债券发行", "发行"});
        duties.put("资金使用", new String[]{"资金使用", "资金拨付", "资金管理"});
        duties.put("运营管理", new String[]{"运营管理", "项目运营", "资产管理运营"});
        duties.put("收入归集", new String[]{"收入归集", "收入上缴", "归集"});
        duties.put("还本付息", new String[]{"还本付息", "本息偿付", "偿债"});
        duties.put("绩效管理", new String[]{"绩效管理", "绩效评价", "绩效监控"});
        duties.put("资产权属", new String[]{"资产权属", "产权归属", "资产归属"});
        List<String> missingDuties = duties.entrySet().stream()
                .filter(e -> !containsAny(text, e.getValue()))
                .map(Map.Entry::getKey)
                .toList();

        boolean ok = missingParties.isEmpty() && missingDuties.size() <= 2;
        List<String> detail = new ArrayList<>();
        detail.add(missingParties.isEmpty() ? "三类责任主体表述齐全"
                : "缺少责任主体：" + String.join("、", missingParties));
        detail.add(missingDuties.isEmpty() ? "七类职责事项表述齐全"
                : "未识别职责事项：" + String.join("、", missingDuties));
        vars.put("CMP_PARTIES_READY" + SUFFIX, 1);
        vars.put("CMP_PARTIES_OK" + SUFFIX, ok ? 1 : 0);
        vars.put("CMP_DETAIL_PARTIES" + SUFFIX, String.join("；", detail));
    }

    /** 事前绩效评估报告与绩效目标表：有真实实施方案文本时检查必备内容；仅有文件名不推断内容完整。 */
    private void resolvePerformance(String text, List<BizProjectFile> files, Map<String, Object> vars) {
        if (!hasText(text)) {
            return;
        }
        boolean evalMentioned = containsAny(text, "事前绩效评估", "绩效评估报告", "绩效评价报告");
        boolean targetMentioned = containsAny(text, "绩效目标表", "绩效目标");
        boolean targetDetail = containsAny(text, "产出指标", "效益指标", "满意度指标", "绩效指标");
        List<String> fileNames = files == null ? List.of() : files.stream()
                .map(BizProjectFile::getFileName)
                .filter(this::hasText)
                .toList();
        boolean evalFile = fileNames.stream().anyMatch(name -> containsAny(name, "绩效评估", "绩效评价"));
        boolean targetFile = fileNames.stream().anyMatch(name -> containsAny(name, "绩效目标"));

        List<String> missing = new ArrayList<>();
        if (!evalMentioned && !evalFile) {
            missing.add("事前绩效评估报告");
        }
        if (!targetMentioned && !targetFile) {
            missing.add("绩效目标表");
        }
        if (targetMentioned && !targetDetail) {
            missing.add("绩效目标细化指标（产出/效益/满意度）");
        }
        vars.put("CMP_PERFORMANCE_READY" + SUFFIX, 1);
        vars.put("CMP_PERFORMANCE_OK" + SUFFIX, missing.isEmpty() ? 1 : 0);
        vars.put("CMP_DETAIL_PERFORMANCE" + SUFFIX, missing.isEmpty()
                ? "事前绩效评估与绩效目标表要素可在真实文本/材料名称中识别"
                : "缺失或内容不完整：" + String.join("、", missing));
    }

    /** 续发项目资金使用进度；已发行金额为 0 视为不适用，已发行但缺进度比例时依据不足。 */
    private void resolveFundUsage(BizProjectArchive archive, Params params, Map<String, Object> vars) {
        if (archive == null || archive.getIssuedAmount() == null) {
            return;
        }
        BigDecimal issued = archive.getIssuedAmount();
        if (issued.compareTo(BigDecimal.ZERO) == 0) {
            vars.put("CMP_USAGE_APPLICABLE" + SUFFIX, 0);
            vars.put("CMP_USAGE_READY" + SUFFIX, 1);
            vars.put("CMP_USAGE_OK" + SUFFIX, 1);
            vars.put("CMP_DETAIL_USAGE" + SUFFIX, "已发行专项债金额为0，资金使用进度校验不适用");
            return;
        }
        BigDecimal ratio = archive.getFundUsageRatio();
        if (ratio == null) {
            vars.put("CMP_USAGE_APPLICABLE" + SUFFIX, 1);
            vars.put("CMP_DETAIL_USAGE" + SUFFIX,
                    "已发行金额=" + issued.stripTrailingZeros().toPlainString() + "万元，但缺少资金使用进度比例");
            return;
        }
        BigDecimal normalized = ratio.compareTo(BigDecimal.ONE) > 0
                ? ratio.divide(BigDecimal.valueOf(100), 6, java.math.RoundingMode.HALF_UP)
                : ratio;
        BigDecimal minRatio = params.decimal("review.usage.min_ratio", new BigDecimal("0.90"));
        boolean ok = normalized.compareTo(minRatio) >= 0;
        vars.put("CMP_USAGE_APPLICABLE" + SUFFIX, 1);
        vars.put("CMP_USAGE_READY" + SUFFIX, 1);
        vars.put("CMP_USAGE_RATIO" + SUFFIX, normalized);
        vars.put("CMP_USAGE_OK" + SUFFIX, ok ? 1 : 0);
        vars.put("CMP_DETAIL_USAGE" + SUFFIX, "资金使用进度="
                + normalized.multiply(BigDecimal.valueOf(100)).setScale(2, java.math.RoundingMode.HALF_UP)
                + "%，评审阈值≥" + minRatio.multiply(BigDecimal.valueOf(100)).stripTrailingZeros().toPlainString()
                + "%");
    }

    private void resolveDeclareAmount(Long projectId, BizProject project, Map<String, Object> vars,
                                      Params params) {
        BigDecimal amount = null;
        String source = null;
        try {
            List<BizProjectDeclare> declares = declareMapper.selectList(
                    new LambdaQueryWrapper<BizProjectDeclare>()
                            .eq(BizProjectDeclare::getProjectId, projectId));
            for (BizProjectDeclare item : declares) {
                String label = item.getItemLabel();
                if (hasText(label) && containsAny(label, "本次", "本期", "本年度", "发行金额", "申请金额")) {
                    amount = firstAmount(item.getItemValue());
                    if (amount != null) {
                        source = "申报项：" + label;
                        break;
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // 申报扩展表不可用时回落到主表申请金额。
        }
        if (amount == null && project.getApplyAmount() != null
                && project.getApplyAmount().compareTo(BigDecimal.ZERO) > 0) {
            amount = project.getApplyAmount();
            source = "项目主表申请金额";
        }
        if (amount == null) {
            return;
        }
        BigDecimal minAmount = params.decimal("review.apply_amount.min_wan", new BigDecimal("500"));
        BigDecimal step = params.decimal("review.apply_amount.step_wan", new BigDecimal("100"));
        boolean minOk = amount.compareTo(minAmount) >= 0;
        boolean stepOk = amount.remainder(step).compareTo(BigDecimal.ZERO) == 0;
        vars.put("CMP_AMOUNT_READY" + SUFFIX, 1);
        vars.put("CMP_AMOUNT_VALUE" + SUFFIX, amount);
        vars.put("CMP_AMOUNT_MIN_OK" + SUFFIX, minOk ? 1 : 0);
        vars.put("CMP_AMOUNT_STEP_OK" + SUFFIX, stepOk ? 1 : 0);
        vars.put("CMP_AMOUNT_OK" + SUFFIX, (minOk && stepOk) ? 1 : 0);
        vars.put("CMP_DETAIL_AMOUNT" + SUFFIX, source + "=" + amount.stripTrailingZeros().toPlainString()
                + "万元；阈值≥" + minAmount.stripTrailingZeros().toPlainString()
                + "万元，按" + step.stripTrailingZeros().toPlainString() + "万元整数倍校验"
                + (minOk ? "" : "；低于金额下限") + (stepOk ? "" : "；不满足整数倍"));
    }

    private void resolveCapital(BizProject project, BizProjectArchive archive, Params params,
                                Map<String, Object> vars) {
        if (archive == null) {
            return;
        }

        BigDecimal investAmount = archive.getInvestAmount();
        if (investAmount != null) {
            boolean investOk = investAmount.compareTo(BigDecimal.ZERO) > 0;
            vars.put("CMP_INVEST_READY" + SUFFIX, 1);
            vars.put("CMP_INVEST_VALUE" + SUFFIX, investAmount);
            vars.put("CMP_INVEST_OK" + SUFFIX, investOk ? 1 : 0);
        }

        BigDecimal minRatio = params.decimal("review.capital.min_ratio", new BigDecimal("0.20"));
        BigDecimal ratio = archive.getCapitalRatio();
        if (ratio == null && archive.getCapitalAmount() != null
                && investAmount != null && investAmount.compareTo(BigDecimal.ZERO) > 0) {
            ratio = archive.getCapitalAmount().divide(investAmount, 6,
                    java.math.RoundingMode.HALF_UP);
        }

        List<String> detail = new ArrayList<>();
        boolean ratioOk = ratio != null && ratio.compareTo(minRatio) >= 0;
        if (investAmount != null && investAmount.compareTo(BigDecimal.ZERO) == 0) {
            vars.put("CMP_CAPITAL_RATIO_READY" + SUFFIX, 1);
            vars.put("CMP_CAPITAL_RATIO_OK" + SUFFIX, 0);
            detail.add("项目总投资为0，资本金比例不合理");
        } else if (ratio != null) {
            vars.put("CMP_CAPITAL_RATIO_READY" + SUFFIX, 1);
            vars.put("CMP_CAPITAL_RATIO" + SUFFIX, ratio);
            vars.put("CMP_CAPITAL_RATIO_OK" + SUFFIX, ratioOk ? 1 : 0);
            detail.add("资本金比例="
                    + ratio.multiply(BigDecimal.valueOf(100)).setScale(2, java.math.RoundingMode.HALF_UP)
                    + "%，阈值≥" + minRatio.multiply(BigDecimal.valueOf(100)).stripTrailingZeros().toPlainString() + "%");
        }

        Integer capitalFlag = archive.getCapitalFlag();
        if (capitalFlag == null) {
            detail.add("缺少专项债是否用作资本金标识");
            vars.put("CMP_DETAIL_CAPITAL" + SUFFIX, String.join("；", detail));
            return;
        }

        int flag = capitalFlag;
        String field = project.getFundField();
        List<String> allowed = params.keywords("review.capital.allowed_fields",
                "交通基础设施,能源,市政建设,生态环保,社会事业,城乡冷链物流基础设施,农林水利,重大水利,保障性安居工程");
        boolean fieldAllowed = field != null && allowed.stream().anyMatch(field::contains);
        boolean ready = flag != 1 || ratio != null;
        boolean ok = flag != 1 || (fieldAllowed && ratioOk);

        detail.add(0, "资本金标识=" + (flag == 1 ? "是" : "否"));
        if (flag == 1) {
            detail.add("投向：" + nullToEmpty(field));
            if (ratio == null && (investAmount == null || investAmount.signum() != 0)) {
                detail.add("缺少资本金比例/金额");
            }
        }
        if (ready) {
            vars.put("CMP_CAPITAL_READY" + SUFFIX, 1);
            vars.put("CMP_CAPITAL_OK" + SUFFIX, ok ? 1 : 0);
        }
        vars.put("CMP_CAPITAL_USED" + SUFFIX, flag);
        vars.put("CMP_CAPITAL_FIELD_OK" + SUFFIX, fieldAllowed ? 1 : 0);
        vars.put("CMP_DETAIL_CAPITAL" + SUFFIX, String.join("；", detail));
    }

    private BizProjectArchive safeArchive(Long projectId) {
        try {
            return archiveMapper.selectById(projectId);
        } catch (RuntimeException e) {
            log.warn("读取项目档案失败 projectId={}: {}", projectId, e.toString());
            return null;
        }
    }

    private List<BizProjectApproval> safeApprovals(Long projectId) {
        try {
            return approvalMapper.selectList(new LambdaQueryWrapper<BizProjectApproval>()
                    .eq(BizProjectApproval::getProjectId, projectId)
                    .orderByAsc(BizProjectApproval::getSort));
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    private List<BizProjectFile> safeFiles(Long projectId) {
        try {
            return fileMapper.selectList(new LambdaQueryWrapper<BizProjectFile>()
                    .eq(BizProjectFile::getProjectId, projectId)
                    .orderByAsc(BizProjectFile::getSort));
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    private String latestImplementationText(Long projectId) {
        try {
            List<BizParseTask> tasks = parseTaskMapper.selectList(new LambdaQueryWrapper<BizParseTask>()
                    .eq(BizParseTask::getProjectId, projectId)
                    .eq(BizParseTask::getStatus, BizParseTask.STATUS_SUCCESS)
                    .eq(BizParseTask::getParseMethod, BizParseTask.METHOD_REAL)
                    .isNotNull(BizParseTask::getResultJson)
                    .orderByDesc(BizParseTask::getId));
            for (BizParseTask task : tasks) {
                String name = task.getFileName() == null ? "" : task.getFileName();
                String type = task.getDocType() == null ? "" : task.getDocType();
                if (!name.contains("实施方案") && !"IMPLEMENT_PLAN".equalsIgnoreCase(type)) {
                    continue;
                }
                JsonNode root = objectMapper.readTree(task.getResultJson());
                String text = root.path("text").asText("");
                if (hasText(text)) {
                    return text;
                }
            }
        } catch (Exception e) {
            log.warn("读取实施方案真实解析文本失败 projectId={}: {}", projectId, e.toString());
        }
        return null;
    }

    private String extractSection(String text, List<String> headings) {
        if (text == null) {
            return "";
        }
        int start = -1;
        for (String heading : headings) {
            int index = text.indexOf(heading);
            if (index >= 0) {
                start = index + heading.length();
                break;
            }
        }
        if (start < 0) {
            return "";
        }
        int end = Math.min(text.length(), start + 4000);
        Matcher nextHeading = Pattern.compile("\\n\\s*(第[一二三四五六七八九十]+[章节]|[0-9]+(?:\\.[0-9]+)*\\s*[\\u4e00-\\u9fa5]{2,20})")
                .matcher(text.substring(start, end));
        if (nextHeading.find()) {
            end = start + nextHeading.start();
        }
        return text.substring(start, end);
    }

    private double duplicateParagraphRatio(String text) {
        if (!hasText(text)) {
            return 0;
        }
        String[] parts = text.split("[。；;\\n]+");
        Map<String, Integer> counts = new LinkedHashMap<>();
        int total = 0;
        for (String part : parts) {
            String key = compact(part);
            if (key.length() < 30) {
                continue;
            }
            total++;
            counts.merge(key, 1, Integer::sum);
        }
        if (total == 0) {
            return 0;
        }
        int duplicated = counts.values().stream().filter(c -> c > 1).mapToInt(c -> c).sum();
        return (double) duplicated / total;
    }

    private LocalDate parseDate(String raw) {
        if (!hasText(raw)) {
            return null;
        }
        String value = raw.trim().replace("日（", "日");
        Matcher matcher = Pattern.compile("\\d{4}[年/\\-.]\\d{1,2}(?:[月/\\-.]\\d{1,2})?日?").matcher(value);
        if (!matcher.find()) {
            return null;
        }
        String normalized = matcher.group()
                .replace("年", "-").replace("月", "-").replace("日", "")
                .replace('.', '-').replace('/', '-');
        String[] parts = normalized.split("-");
        try {
            int year = Integer.parseInt(parts[0]);
            int month = Integer.parseInt(parts[1]);
            int day = parts.length >= 3 && !parts[2].isBlank() ? Integer.parseInt(parts[2]) : 1;
            return LocalDate.of(year, month, day);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private boolean containsAny(String text, String... keywords) {
        if (!hasText(text)) {
            return false;
        }
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private String joinText(String... values) {
        StringBuilder sb = new StringBuilder();
        for (String value : values) {
            if (hasText(value)) {
                sb.append(value).append('\n');
            }
        }
        return sb.toString();
    }

    private String compact(String text) {
        return text == null ? "" : text.replaceAll("\\s+", "");
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private BigDecimal firstAmount(String raw) {
        if (!hasText(raw)) {
            return null;
        }
        Matcher matcher = AMOUNT_PATTERN.matcher(raw);
        if (!matcher.find()) {
            return null;
        }
        try {
            return new BigDecimal(matcher.group().replace(",", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private StatusKind classifyStatus(String text) {
        String value = text.replaceAll("\\s+", "");
        if (containsAny(value, "竣工", "完工", "投产", "交付使用")) {
            return StatusKind.COMPLETED;
        }
        if (containsAny(value, "未开工", "尚未开工", "拟建", "待建", "新开工")) {
            return StatusKind.NOT_STARTED;
        }
        if (containsAny(value, "在建", "已开工", "续建", "建设中", "主体工程", "预计年底")) {
            return StatusKind.STARTED;
        }
        return StatusKind.UNKNOWN;
    }

    private enum StatusKind {
        NOT_STARTED, STARTED, COMPLETED, UNKNOWN
    }

    private static class Params {
        private final Map<String, SysParam> params;

        private Params(Map<String, SysParam> params) {
            this.params = params;
        }

        static Params load(SysParamMapper mapper) {
            Map<String, SysParam> map = new LinkedHashMap<>();
            try {
                List<SysParam> rows = mapper.selectParams(List.of(
                        "review.compliance.forbidden_keywords",
                        "review.content.min_length",
                        "review.content.max_duplicate_ratio",
                        "review.apply_amount.min_wan",
                        "review.apply_amount.step_wan",
                        "review.capital.allowed_fields",
                        "review.capital.min_ratio"
                ));
                for (SysParam row : rows) {
                    map.putIfAbsent(row.getParamKey(), row);
                }
            } catch (RuntimeException ignored) {
                // 参数表不可用时使用代码默认值；迁移会写入正式参数。
            }
            return new Params(map);
        }

        String raw(String key, String defaultValue) {
            SysParam param = params.get(key);
            if (param == null) {
                return defaultValue;
            }
            String value = param.getParamValue();
            if (value == null || value.isBlank()) {
                value = param.getDefaultValue();
            }
            return value == null || value.isBlank() ? defaultValue : value.trim();
        }

        List<String> keywords(String key, String defaultValue) {
            return java.util.Arrays.stream(raw(key, defaultValue).split("[,，;；\\n]+"))
                    .map(String::trim).filter(s -> !s.isEmpty()).toList();
        }

        int integer(String key, int defaultValue) {
            try {
                return Integer.parseInt(raw(key, String.valueOf(defaultValue)).replaceAll("[^0-9-]", ""));
            } catch (NumberFormatException e) {
                return defaultValue;
            }
        }

        BigDecimal decimal(String key, BigDecimal defaultValue) {
            try {
                return new BigDecimal(raw(key, defaultValue.toPlainString())
                        .replaceAll("[^0-9.\\-]", ""));
            } catch (NumberFormatException e) {
                return defaultValue;
            }
        }
    }
}
