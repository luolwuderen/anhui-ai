package cn.com.css.system.service.impl;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.dto.AuditAnalysisVO;
import cn.com.css.system.dto.AuditAnomaliesVO;
import cn.com.css.system.dto.AuditAttentionItemVO;
import cn.com.css.system.dto.AuditAttentionVO;
import cn.com.css.system.dto.AuditBaselineVO;
import cn.com.css.system.dto.AuditChainBreakVO;
import cn.com.css.system.dto.AuditCompareSectionVO;
import cn.com.css.system.dto.AuditCompareVO;
import cn.com.css.system.dto.AuditDeltaRowVO;
import cn.com.css.system.dto.AuditExportFile;
import cn.com.css.system.dto.AuditHashRowVO;
import cn.com.css.system.dto.AuditHourRowVO;
import cn.com.css.system.dto.AuditInsightQuery;
import cn.com.css.system.dto.AuditIntegrityVO;
import cn.com.css.system.dto.AuditLogDetailVO;
import cn.com.css.system.dto.AuditLoginCheckVO;
import cn.com.css.system.dto.AuditObjectDetailVO;
import cn.com.css.system.dto.AuditObjectListVO;
import cn.com.css.system.dto.AuditObjectRiskListVO;
import cn.com.css.system.dto.AuditObjectRiskVO;
import cn.com.css.system.dto.AuditObjectRowVO;
import cn.com.css.system.dto.AuditOperatorBaselineListVO;
import cn.com.css.system.dto.AuditOperatorBaselineVO;
import cn.com.css.system.dto.AuditOperatorHourRowVO;
import cn.com.css.system.dto.AuditOperatorModuleRowVO;
import cn.com.css.system.dto.AuditOperatorProfileRowVO;
import cn.com.css.system.dto.AuditReportCompareVO;
import cn.com.css.system.dto.AuditReportVO;
import cn.com.css.system.dto.AuditSummaryVO;
import cn.com.css.system.dto.AuditThresholdVO;
import cn.com.css.system.dto.AuditTimelineEventVO;
import cn.com.css.system.dto.AuditTimelineVO;
import cn.com.css.system.dto.WorkbenchBarVO;
import cn.com.css.system.dto.WorkbenchDayCountVO;
import cn.com.css.system.dto.WorkbenchKVVO;
import cn.com.css.system.entity.SysAuditDisposal;
import cn.com.css.system.entity.SysAuditLog;
import cn.com.css.system.entity.SysAuditReport;
import cn.com.css.system.entity.SysLoginLog;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.AuditDisposalMapper;
import cn.com.css.system.mapper.AuditInsightMapper;
import cn.com.css.system.mapper.SysParamMapper;
import cn.com.css.system.service.AuditDisposalService;
import cn.com.css.system.service.AuditExportService;
import cn.com.css.system.service.AuditInsightService;
import cn.com.css.system.service.AuditReportArchiveService;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * {@link AuditInsightService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class AuditInsightServiceImpl implements AuditInsightService {

    private static final int TREND_DAYS = 7;
    private static final int TREND_MAX_DAYS = 31;
    private static final int TOP_LIMIT = 9;
    private static final int MODULE_LIMIT = 10;
    private static final int INTEGRITY_LIMIT = 5000;
    private static final int BREAK_LIMIT = 50;
    private static final int EXPORT_LIMIT = 5000;
    private static final int ANOMALY_LIMIT = 5;
    private static final int FREQUENT_SCAN_LIMIT = 20;
    private static final int LOGIN_EVENT_LIMIT = 30;
    private static final int SESSION_IP_LIMIT = 6;
    private static final int TIMELINE_LIMIT = 60;
    private static final int OBJECT_LIMIT = 12;
    private static final int RISK_CANDIDATE_LIMIT = 200;
    private static final int RISK_LIMIT = 8;
    private static final int RISK_HIGH = 60;
    private static final int RISK_MEDIUM = 30;
    private static final int BASELINE_CANDIDATE_LIMIT = 200;
    private static final int BASELINE_LIMIT = 8;
    private static final int BASELINE_MIN_NIGHT_LINE = 10;
    private static final String DISPOSAL_NONE = "NONE";
    private static final int COMPARE_LIMIT = 200;
    private static final int COMPARE_TOP = 6;
    private static final int OBJECT_EVENT_LIMIT = 100;
    private static final int OBJECT_LOGIN_LIMIT = 30;
    private static final java.util.regex.Pattern USER_TARGET =
            java.util.regex.Pattern.compile("^sys_user#(\\d+)$");
    private static final int HOURS = 24;
    private static final int DEFAULT_NIGHT_START = 22;
    private static final int DEFAULT_NIGHT_END = 6;
    private static final int DEFAULT_FREQUENT_FACTOR = 2;
    private static final int DEFAULT_FREQUENT_MIN = 3;
    private static final int DEFAULT_FAIL_RATE = 20;
    private static final List<String> THRESHOLD_KEYS = List.of("audit.night.start", "audit.night.end",
            "audit.frequent.factor", "audit.frequent.min", "audit.fail.rate");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final AuditInsightMapper auditInsightMapper;
    private final SysParamMapper sysParamMapper;
    private final AuditService auditService;
    private final AuditExportService auditExportService;
    private final AuditDisposalMapper auditDisposalMapper;
    private final AuditReportArchiveService auditReportArchiveService;

    @Override
    public AuditAnalysisVO analysis(String keyword, String module, String username, String result,
                                    String startDate, String endDate) {
        LocalDate today = LocalDate.now();
        LocalDate startDay = parseDate(startDate, today.minusDays(TREND_DAYS - 1L));
        LocalDate endDay = parseDate(endDate, today);
        if (startDay.isAfter(endDay)) {
            throw new BizException("开始日期不能晚于结束日期");
        }

        AuditThresholdVO thresholds = thresholds();
        AuditInsightQuery query = buildQuery(keyword, module, username, result, startDay, endDay, thresholds);
        LocalDate trendFrom = startDay.isBefore(endDay.minusDays(TREND_MAX_DAYS - 1L))
                ? endDay.minusDays(TREND_MAX_DAYS - 1L) : startDay;
        query.setTrendStart(trendFrom.atStartOfDay());

        AuditSummaryVO summary = auditInsightMapper.selectSummary(query);
        AuditAnalysisVO vo = new AuditAnalysisVO();
        vo.setSummary(summary);
        vo.setThresholds(thresholds);
        vo.setTrend(bars(auditInsightMapper.selectDaily(query), trendFrom, endDay));
        vo.setHourStats(hourStats(auditInsightMapper.selectHourly(query)));
        vo.setModuleStats(percentify(auditInsightMapper.selectModuleStats(query, MODULE_LIMIT)));
        vo.setOperatorTop(percentify(auditInsightMapper.selectOperatorTop(query, TOP_LIMIT)));
        vo.setResultStats(resultStats(summary));
        vo.setRangeLabel(startDay + " 至 " + endDay);

        // 上一等长区间：用于环比展示，口径与当前区间一致（同样的筛选条件）
        long span = ChronoUnit.DAYS.between(startDay, endDay) + 1;
        LocalDate previousEnd = startDay.minusDays(1);
        LocalDate previousStart = previousEnd.minusDays(span - 1);
        vo.setPreviousSummary(auditInsightMapper.selectSummary(rangeQuery(query, previousStart, previousEnd)));
        vo.setPreviousRangeLabel(previousStart + " 至 " + previousEnd);
        return vo;
    }

    @Override
    public AuditCompareVO compare(String keyword, String module, String username, String result,
                                  String startDate, String endDate) {
        LocalDate today = LocalDate.now();
        LocalDate startDay = parseDate(startDate, today.minusDays(TREND_DAYS - 1L));
        LocalDate endDay = parseDate(endDate, today);
        if (startDay.isAfter(endDay)) {
            throw new BizException("开始日期不能晚于结束日期");
        }

        long span = ChronoUnit.DAYS.between(startDay, endDay) + 1;
        LocalDate previousEnd = startDay.minusDays(1);
        LocalDate previousStart = previousEnd.minusDays(span - 1);

        AuditInsightQuery current = buildQuery(keyword, module, username, result, startDay, endDay, thresholds());
        AuditInsightQuery previous = rangeQuery(current, previousStart, previousEnd);

        AuditCompareVO vo = new AuditCompareVO();
        vo.setRangeLabel(startDay + " 至 " + endDay);
        vo.setPreviousRangeLabel(previousStart + " 至 " + previousEnd);
        vo.setModules(section("模块", auditInsightMapper.selectModuleStats(current, COMPARE_LIMIT),
                auditInsightMapper.selectModuleStats(previous, COMPARE_LIMIT)));
        vo.setOperators(section("操作人", auditInsightMapper.selectOperatorTop(current, COMPARE_LIMIT),
                auditInsightMapper.selectOperatorTop(previous, COMPARE_LIMIT)));
        vo.setNote("上一区间为当前区间等长前移（" + previousStart + " 至 " + previousEnd
                + "），口径与当前检索条件一致；新增指上一区间无记录、当前区间出现，减少为反向；"
                + "变化幅度按条数差计算，百分比在上一区间有数据时给出，最多各展示 " + COMPARE_TOP + " 条。");
        return vo;
    }

    @Override
    public AuditReportCompareVO compareArchives(Long leftId, Long rightId) {
        if (leftId == null || rightId == null) {
            throw new BizException("请选择两份归档报告");
        }
        if (leftId.equals(rightId)) {
            throw new BizException("基准与对照不能是同一份归档报告");
        }
        SysAuditReport left = auditReportArchiveService.load(leftId);
        SysAuditReport right = auditReportArchiveService.load(rightId);
        AuditThresholdVO thresholds = thresholds();
        AuditInsightQuery leftQuery = archiveQuery(left, thresholds);
        AuditInsightQuery rightQuery = archiveQuery(right, thresholds);

        long leftTotal = left.getTotalCount() == null ? 0 : left.getTotalCount();
        long rightTotal = right.getTotalCount() == null ? 0 : right.getTotalCount();
        long leftFail = left.getFailCount() == null ? 0 : left.getFailCount();
        long rightFail = right.getFailCount() == null ? 0 : right.getFailCount();
        double leftRate = failRate(leftFail, leftTotal);
        double rightRate = failRate(rightFail, rightTotal);

        AuditReportCompareVO vo = new AuditReportCompareVO();
        vo.setLeft(auditReportArchiveService.toVO(left));
        vo.setRight(auditReportArchiveService.toVO(right));
        vo.setTotalDelta(rightTotal - leftTotal);
        vo.setFailDelta(rightFail - leftFail);
        vo.setLeftFailRate(leftRate);
        vo.setRightFailRate(rightRate);
        vo.setFailRateDelta(Math.round((rightRate - leftRate) * 10) / 10.0);
        vo.setModules(section("模块", auditInsightMapper.selectModuleStats(rightQuery, COMPARE_LIMIT),
                auditInsightMapper.selectModuleStats(leftQuery, COMPARE_LIMIT)));
        vo.setOperators(section("操作人", auditInsightMapper.selectOperatorTop(rightQuery, COMPARE_LIMIT),
                auditInsightMapper.selectOperatorTop(leftQuery, COMPARE_LIMIT)));
        vo.setNote("差异方向为对照（右）- 基准（左）；总数与失败数取归档快照值，"
                + "模块与操作人分布按归档保存的筛选口径重新统计，若日志仍在写入，分布可能与快照略有差异；只读不写留痕。");
        return vo;
    }

    private AuditInsightQuery archiveQuery(SysAuditReport report, AuditThresholdVO thresholds) {
        return buildQuery(report.getKeyword(), report.getModule(), report.getUsername(), report.getResult(),
                report.getStartDate(), report.getEndDate(), thresholds);
    }

    private double failRate(long fail, long total) {
        return total == 0 ? 0 : Math.round(fail * 1000.0 / total) / 10.0;
    }

    /**
     * 单维度对比：以维度名称对齐两期计数，拆分增加与减少 TOP，并统计新增来源数。
     */
    private AuditCompareSectionVO section(String label, List<WorkbenchKVVO> currentRows,
                                          List<WorkbenchKVVO> previousRows) {
        Map<String, Long> currentIndex = countIndex(currentRows);
        Map<String, Long> previousIndex = countIndex(previousRows);
        Map<String, long[]> merged = new LinkedHashMap<>();
        for (Map.Entry<String, Long> entry : currentIndex.entrySet()) {
            merged.computeIfAbsent(entry.getKey(), key -> new long[2])[0] = entry.getValue();
        }
        for (Map.Entry<String, Long> entry : previousIndex.entrySet()) {
            merged.computeIfAbsent(entry.getKey(), key -> new long[2])[1] = entry.getValue();
        }

        List<AuditDeltaRowVO> rows = new ArrayList<>();
        long newCount = 0;
        long changedCount = 0;
        for (Map.Entry<String, long[]> entry : merged.entrySet()) {
            AuditDeltaRowVO row = deltaRow(entry.getKey(), entry.getValue()[0], entry.getValue()[1]);
            if ("NEW".equals(row.getTrend())) {
                newCount++;
            }
            if (row.getDelta() != 0) {
                changedCount++;
            }
            rows.add(row);
        }

        List<AuditDeltaRowVO> increases = rows.stream()
                .filter(row -> row.getDelta() > 0)
                .sorted(Comparator.comparingLong(AuditDeltaRowVO::getDelta).reversed())
                .limit(COMPARE_TOP)
                .toList();
        List<AuditDeltaRowVO> decreases = rows.stream()
                .filter(row -> row.getDelta() < 0)
                .sorted(Comparator.comparingLong(AuditDeltaRowVO::getDelta))
                .limit(COMPARE_TOP)
                .toList();

        AuditCompareSectionVO section = new AuditCompareSectionVO();
        section.setLabel(label);
        section.setNewCount(newCount);
        section.setChangedCount(changedCount);
        section.setIncreases(increases);
        section.setDecreases(decreases);
        return section;
    }

    private Map<String, Long> countIndex(List<WorkbenchKVVO> rows) {
        Map<String, Long> index = new HashMap<>();
        for (WorkbenchKVVO row : safe(rows)) {
            index.merge(row.getName() == null ? "（空）" : row.getName(), row.getNum(), Long::sum);
        }
        return index;
    }

    private AuditDeltaRowVO deltaRow(String name, long current, long previous) {
        AuditDeltaRowVO row = new AuditDeltaRowVO();
        row.setName(name);
        row.setCurrent(current);
        row.setPrevious(previous);
        row.setDelta(current - previous);
        if (previous > 0) {
            row.setDeltaPercent((int) Math.round((current - previous) * 100.0 / previous));
        }
        if (previous == 0) {
            row.setTrend(current > 0 ? "NEW" : "FLAT");
        } else if (current == 0) {
            row.setTrend("DOWN");
        } else {
            row.setTrend(current > previous ? "UP" : current < previous ? "DOWN" : "FLAT");
        }
        return row;
    }

    @Override
    public List<String> modules() {
        return auditInsightMapper.selectModules();
    }

    @Override
    public AuditIntegrityVO integrity() {
        long total = auditInsightMapper.countAll();
        List<AuditHashRowVO> rows = new ArrayList<>(auditInsightMapper.selectHashRows(INTEGRITY_LIMIT));
        Collections.reverse(rows);

        boolean limited = total > rows.size();
        long broken = 0;
        Long firstBrokenId = null;
        String firstBrokenTime = null;
        boolean genesisOk = true;
        List<AuditChainBreakVO> breaks = new ArrayList<>();

        for (int i = 0; i < rows.size(); i++) {
            AuditHashRowVO row = rows.get(i);
            boolean linked;
            String expected;
            String breakType;
            if (i == 0) {
                expected = "GENESIS";
                linked = limited || "GENESIS".equals(row.getPrevHash());
                genesisOk = linked;
                breakType = "GENESIS";
            } else {
                expected = rows.get(i - 1).getHash();
                linked = Objects.equals(row.getPrevHash(), expected);
                breakType = "CHAIN";
            }
            if (!linked) {
                broken++;
                if (firstBrokenId == null) {
                    firstBrokenId = row.getId();
                    firstBrokenTime = row.getCreateTime() == null ? null : row.getCreateTime().format(TIME);
                }
                // 断点明细有上限，避免异常数据导致响应过大
                if (breaks.size() < BREAK_LIMIT) {
                    breaks.add(chainBreak(row, breakType, expected));
                }
            }
        }

        AuditIntegrityVO vo = new AuditIntegrityVO();
        vo.setTotal(total);
        vo.setChecked(rows.size());
        vo.setLinkedCount(rows.size() - broken);
        vo.setBrokenCount(broken);
        vo.setFirstBrokenId(firstBrokenId);
        vo.setFirstBrokenTime(firstBrokenTime);
        vo.setGenesisOk(genesisOk);
        vo.setLimited(limited);
        vo.setStatus(broken == 0 ? "PASS" : "FAIL");
        vo.setCheckedAt(LocalDateTime.now().format(TIME));
        vo.setBreaks(breaks);
        vo.setBreakTruncated(broken > breaks.size());
        vo.setNote("校验范围：" + (limited ? "最近 " + rows.size() + " 条（共 " + total + " 条）" : "全部 " + total + " 条")
                + "；逐条比对 prev_hash 与上一条 hash，日志表仅追加写入；断点明细最多返回 " + BREAK_LIMIT
                + " 条，可按日志下钻查看字段快照。");
        return vo;
    }

    /**
     * 断点明细：以哈希行为准，补充日志中的操作人与业务字段；日志已被删除时仅保留哈希信息。
     */
    private AuditChainBreakVO chainBreak(AuditHashRowVO row, String breakType, String expected) {
        AuditChainBreakVO vo = new AuditChainBreakVO();
        vo.setId(row.getId());
        vo.setCreateTime(row.getCreateTime() == null ? null : row.getCreateTime().format(TIME));
        vo.setBreakType(breakType);
        vo.setBreakTypeLabel("GENESIS".equals(breakType) ? "首条缺少创世哈希" : "链式断开");
        vo.setPrevHash(row.getPrevHash());
        vo.setExpectedHash(expected);
        vo.setHash(row.getHash());

        SysAuditLog log = auditInsightMapper.selectLog(row.getId());
        if (log != null) {
            vo.setUsername(log.getUsername());
            vo.setModule(log.getModule());
            vo.setAction(log.getAction());
            vo.setTarget(log.getTarget());
            vo.setResult(log.getResult());
            vo.setIp(log.getIp());
        }
        return vo;
    }

    @Override
    public AuditExportFile exportIntegrityBreaks() {
        AuditIntegrityVO integrity = integrity();
        List<AuditChainBreakVO> breaks = safe(integrity.getBreaks());

        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("日志ID,操作时间,操作人,模块,动作,操作对象,结果,断点类型,记录上一条哈希,应然上一条哈希,本条哈希,IP\n");
        for (AuditChainBreakVO row : breaks) {
            csv.append(row.getId() == null ? "" : row.getId()).append(',')
                    .append(cell(row.getCreateTime())).append(',')
                    .append(cell(row.getUsername())).append(',')
                    .append(cell(row.getModule())).append(',')
                    .append(cell(row.getAction())).append(',')
                    .append(cell(row.getTarget())).append(',')
                    .append(cell(row.getResult())).append(',')
                    .append(cell(row.getBreakTypeLabel())).append(',')
                    .append(cell(row.getPrevHash())).append(',')
                    .append(cell(row.getExpectedHash())).append(',')
                    .append(cell(row.getHash())).append(',')
                    .append(cell(row.getIp())).append('\n');
        }
        csv.append('\n');
        csv.append("校验状态,").append(cell(integrity.getStatus())).append('\n');
        csv.append("校验时间,").append(cell(integrity.getCheckedAt())).append('\n');
        csv.append("断点条数,").append(integrity.getBrokenCount()).append('\n');
        csv.append("明细截断,").append(integrity.isBreakTruncated() ? "是" : "否").append('\n');

        String fileName = "审计哈希断点-" + LocalDate.now() + ".csv";
        auditService.record("操作日志", "导出哈希断点", "sys_audit_log", "SUCCESS",
                "校验状态：" + integrity.getStatus() + "；断点条数：" + integrity.getBrokenCount());

        AuditExportFile file = new AuditExportFile();
        file.setContent(csv.toString().getBytes(StandardCharsets.UTF_8));
        file.setFileName(fileName);
        file.setRowCount(breaks.size());
        file.setConditionText("哈希链校验断点清单");
        return file;
    }

    @Override
    public AuditLogDetailVO detail(Long id) {
        if (id == null) {
            throw new BizException("日志编号不能为空");
        }
        SysAuditLog log = auditInsightMapper.selectLog(id);
        if (log == null) {
            throw new BizException("日志不存在");
        }
        AuditHashRowVO previous = auditInsightMapper.selectPrev(id);
        AuditHashRowVO next = auditInsightMapper.selectNext(id);

        boolean genesis = previous == null;
        boolean prevMatches = genesis
                ? "GENESIS".equals(log.getPrevHash())
                : Objects.equals(log.getPrevHash(), previous.getHash());
        Boolean nextMatches = next == null ? null : Objects.equals(next.getPrevHash(), log.getHash());
        boolean pass = prevMatches && (nextMatches == null || nextMatches);

        AuditLogDetailVO vo = new AuditLogDetailVO();
        vo.setId(log.getId());
        vo.setUserId(log.getUserId());
        vo.setUsername(log.getUsername());
        vo.setModule(log.getModule());
        vo.setAction(log.getAction());
        vo.setTarget(log.getTarget());
        vo.setResult(log.getResult());
        vo.setDetail(log.getDetail());
        vo.setIp(log.getIp());
        vo.setPrevHash(log.getPrevHash());
        vo.setHash(log.getHash());
        vo.setCreateTime(log.getCreateTime());
        vo.setPrevId(previous == null ? null : previous.getId());
        vo.setNextId(next == null ? null : next.getId());
        vo.setGenesis(genesis);
        vo.setPrevMatches(prevMatches);
        vo.setNextMatches(nextMatches);
        vo.setStatus(pass ? "PASS" : "FAIL");
        vo.setNote(chainNote(previous, next, prevMatches, nextMatches));
        return vo;
    }

    @Override
    public AuditAnomaliesVO anomalies(String startDate, String endDate) {
        LocalDate today = LocalDate.now();
        LocalDate startDay = parseDate(startDate, today.minusDays(TREND_DAYS - 1L));
        LocalDate endDay = parseDate(endDate, today);
        if (startDay.isAfter(endDay)) {
            throw new BizException("开始日期不能晚于结束日期");
        }
        AuditThresholdVO thresholds = thresholds();
        AuditInsightQuery query = buildQuery(null, null, null, null, startDay, endDay, thresholds);

        AuditAnomaliesVO vo = new AuditAnomaliesVO();
        vo.setRangeLabel(startDay + " 至 " + endDay);
        vo.setThresholds(thresholds);
        vo.setFailedLoginTotal(auditInsightMapper.countFailedLogin(query.getStart(), query.getEnd()));
        vo.setFailedLoginTop(percentify(
                auditInsightMapper.selectFailedLoginTop(query.getStart(), query.getEnd(), ANOMALY_LIMIT)));
        vo.setFrequentOperators(percentify(frequentOperators(
                auditInsightMapper.selectSummary(query),
                auditInsightMapper.selectOperatorTop(query, FREQUENT_SCAN_LIMIT), thresholds)));
        vo.setDeniedGrants(percentify(auditInsightMapper.selectDeniedGrantTop(query, ANOMALY_LIMIT)));
        vo.setNightOperators(percentify(auditInsightMapper.selectNightOperatorTop(query, ANOMALY_LIMIT)));
        vo.setNote("失败登录来自登录日志，其余来自操作日志；高频口径为操作次数达到人均 "
                + thresholds.getFrequentFactor() + " 倍且不少于 " + thresholds.getFrequentMin()
                + " 次；夜间时段为 " + hourLabel(thresholds.getNightStart()) + " — "
                + hourLabel(thresholds.getNightEnd()) + "。");
        return vo;
    }

    @Override
    public AuditLoginCheckVO loginCheck(String username, String startDate, String endDate) {
        String account = requireUsername(username);
        LocalDate today = LocalDate.now();
        LocalDate startDay = parseDate(startDate, today.minusDays(TREND_DAYS - 1L));
        LocalDate endDay = parseDate(endDate, today);
        if (startDay.isAfter(endDay)) {
            throw new BizException("开始日期不能晚于结束日期");
        }
        LocalDateTime start = startDay.atStartOfDay();
        LocalDateTime end = endDay.atTime(LocalTime.MAX);

        long total = auditInsightMapper.countLogin(start, end, account);
        long failed = auditInsightMapper.countLoginFailed(start, end, account);

        AuditLoginCheckVO vo = new AuditLoginCheckVO();
        vo.setUsername(account);
        vo.setRangeLabel(startDay + " 至 " + endDay);
        vo.setTotal(total);
        vo.setFailed(failed);
        vo.setSuccess(Math.max(0, total - failed));
        vo.setActiveSessionCount(auditInsightMapper.countActiveSessions(account));
        vo.setSessionIps(safe(auditInsightMapper.selectActiveSessionIps(account, SESSION_IP_LIMIT)));
        vo.setEvents(safe(auditInsightMapper.selectLoginEvents(start, end, account, LOGIN_EVENT_LIMIT)));
        vo.setNote("登录记录来自登录日志，在线会话按 status=1 实时统计；失败登录 " + failed
                + " 次，占 " + percent(failed, total) + "%。");
        return vo;
    }

    @Override
    public AuditTimelineVO timeline(String username, String startDate, String endDate) {
        String account = requireUsername(username);
        LocalDate today = LocalDate.now();
        LocalDate startDay = parseDate(startDate, today.minusDays(TREND_DAYS - 1L));
        LocalDate endDay = parseDate(endDate, today);
        if (startDay.isAfter(endDay)) {
            throw new BizException("开始日期不能晚于结束日期");
        }
        LocalDateTime start = startDay.atStartOfDay();
        LocalDateTime end = endDay.atTime(LocalTime.MAX);

        List<AuditTimelineEventVO> events = new ArrayList<>();
        for (SysAuditLog row : safe(auditInsightMapper.selectUserRows(account, start, end, TIMELINE_LIMIT))) {
            events.add(event("操作", row.getId(), row.getCreateTime(), row.getModule(), row.getAction(),
                    row.getTarget(), row.getResult(), row.getIp(), row.getDetail()));
        }
        for (SysLoginLog row : safe(auditInsightMapper.selectLoginEvents(start, end, account, TIMELINE_LIMIT))) {
            boolean success = Integer.valueOf(1).equals(row.getSuccess());
            String detail = success ? (blankToNull(row.getClient()) == null ? null : "客户端：" + row.getClient())
                    : "失败原因：" + (row.getFailReason() == null ? "未记录" : row.getFailReason());
            events.add(event("登录", row.getId(), row.getCreateTime(), "登录认证",
                    success ? "登录成功" : "登录失败", row.getClient(), success ? "SUCCESS" : "FAIL",
                    row.getIp(), detail));
        }
        events.sort(Comparator.comparing(AuditTimelineEventVO::getTime,
                Comparator.nullsLast(Comparator.<LocalDateTime>reverseOrder())));
        if (events.size() > TIMELINE_LIMIT) {
            events = new ArrayList<>(events.subList(0, TIMELINE_LIMIT));
        }

        AuditTimelineVO vo = new AuditTimelineVO();
        vo.setUsername(account);
        vo.setRangeLabel(startDay + " 至 " + endDay);
        vo.setEvents(events);
        vo.setNote("时间线合并操作日志与登录日志，按发生时间倒序，最多展示 " + TIMELINE_LIMIT + " 条；"
                + "操作记录取该账号精确匹配。");
        return vo;
    }

    @Override
    public AuditObjectListVO objects(String keyword, String startDate, String endDate) {
        LocalDate today = LocalDate.now();
        LocalDate startDay = parseDate(startDate, today.minusDays(TREND_DAYS - 1L));
        LocalDate endDay = parseDate(endDate, today);
        if (startDay.isAfter(endDay)) {
            throw new BizException("开始日期不能晚于结束日期");
        }

        AuditObjectListVO vo = new AuditObjectListVO();
        vo.setRangeLabel(startDay + " 至 " + endDay);
        vo.setObjects(safe(auditInsightMapper.selectObjectRows(blankToNull(keyword),
                startDay.atStartOfDay(), endDay.atTime(LocalTime.MAX), OBJECT_LIMIT)));
        vo.setNote("按模块 + 操作对象聚合，取操作次数 TOP " + OBJECT_LIMIT + "；对象为空的记录不计入；"
                + "点击对象可查看该对象在当前区间内的全部操作与首末操作时间。");
        return vo;
    }

    @Override
    public AuditObjectDetailVO objectDetail(String module, String target, String startDate, String endDate) {
        String moduleName = blankToNull(module);
        String targetName = blankToNull(target);
        if (moduleName == null || targetName == null) {
            throw new BizException("操作对象不能为空");
        }
        LocalDate today = LocalDate.now();
        LocalDate startDay = parseDate(startDate, today.minusDays(TREND_DAYS - 1L));
        LocalDate endDay = parseDate(endDate, today);
        if (startDay.isAfter(endDay)) {
            throw new BizException("开始日期不能晚于结束日期");
        }
        LocalDateTime start = startDay.atStartOfDay();
        LocalDateTime end = endDay.atTime(LocalTime.MAX);

        AuditObjectRowVO summary = auditInsightMapper.selectObjectSummary(moduleName, targetName, start, end);
        long total = summary == null ? 0 : summary.getNum();
        long fail = summary == null ? 0 : summary.getFailCount();

        List<AuditTimelineEventVO> events = new ArrayList<>();
        for (SysAuditLog row : safe(auditInsightMapper.selectObjectEvents(moduleName, targetName,
                start, end, OBJECT_EVENT_LIMIT))) {
            events.add(event("操作", row.getId(), row.getCreateTime(), row.getModule(), row.getAction(),
                    row.getTarget(), row.getResult(), row.getIp(), row.getDetail()));
        }

        String account = accountOfTarget(targetName);
        if (account != null) {
            for (SysLoginLog row : safe(auditInsightMapper.selectLoginEvents(start, end, account, OBJECT_LOGIN_LIMIT))) {
                boolean success = Integer.valueOf(1).equals(row.getSuccess());
                String detail = success ? (blankToNull(row.getClient()) == null ? null : "客户端：" + row.getClient())
                        : "失败原因：" + (row.getFailReason() == null ? "未记录" : row.getFailReason());
                events.add(event("登录", row.getId(), row.getCreateTime(), "登录认证",
                        success ? "登录成功" : "登录失败", row.getClient(), success ? "SUCCESS" : "FAIL",
                        row.getIp(), detail));
            }
            events.sort(Comparator.comparing(AuditTimelineEventVO::getTime,
                    Comparator.nullsLast(Comparator.<LocalDateTime>reverseOrder())));
            if (events.size() > OBJECT_EVENT_LIMIT) {
                events = new ArrayList<>(events.subList(0, OBJECT_EVENT_LIMIT));
            }
        }

        AuditObjectDetailVO vo = new AuditObjectDetailVO();
        vo.setModule(moduleName);
        vo.setTarget(targetName);
        vo.setAccount(account);
        vo.setRangeLabel(startDay + " 至 " + endDay);
        vo.setTotal(total);
        vo.setFailCount(fail);
        vo.setSuccessCount(Math.max(0, total - fail));
        vo.setOperatorCount(summary == null ? 0 : summary.getOperatorCount());
        vo.setFirstTime(summary == null ? null : summary.getFirstTime());
        vo.setLastTime(summary == null ? null : summary.getLastTime());
        vo.setEvents(events);
        vo.setNote(account == null
                ? "对象操作记录按模块 + 对象精确匹配，按发生时间倒序，最多展示 " + OBJECT_EVENT_LIMIT + " 条。"
                : "对象为用户实体，已关联账号 " + account + " 的登录事件；操作与登录事件合并后按时间倒序，最多展示 "
                + OBJECT_EVENT_LIMIT + " 条。");
        return vo;
    }

    @Override
    public AuditObjectRiskListVO objectRisk(String keyword, String startDate, String endDate, String disposal) {
        LocalDate today = LocalDate.now();
        LocalDate startDay = parseDate(startDate, today.minusDays(TREND_DAYS - 1L));
        LocalDate endDay = parseDate(endDate, today);
        if (startDay.isAfter(endDay)) {
            throw new BizException("开始日期不能晚于结束日期");
        }
        String disposalFilter = parseDisposalFilter(disposal);

        AuditThresholdVO thresholds = thresholds();
        List<AuditObjectRiskVO> candidates = new ArrayList<>(safe(auditInsightMapper.selectObjectRiskRows(
                blankToNull(keyword), startDay.atStartOfDay(), endDay.atTime(LocalTime.MAX),
                thresholds.getNightStart(), thresholds.getNightEnd(), RISK_CANDIDATE_LIMIT)));

        long operations = candidates.stream().mapToLong(AuditObjectRiskVO::getNum).sum();
        double average = candidates.isEmpty() ? 0 : operations * 1.0 / candidates.size();
        for (AuditObjectRiskVO row : candidates) {
            scoreObjectRisk(row, average, thresholds);
        }
        annotateDisposal(candidates);
        if (disposalFilter != null) {
            candidates.removeIf(row -> DISPOSAL_NONE.equals(disposalFilter)
                    ? row.getDisposalStatus() != null
                    : !disposalFilter.equals(row.getDisposalStatus()));
        }

        long high = 0;
        long medium = 0;
        for (AuditObjectRiskVO row : candidates) {
            if ("high".equals(row.getRiskLevel())) {
                high++;
            } else if ("medium".equals(row.getRiskLevel())) {
                medium++;
            }
        }
        Comparator<AuditObjectRiskVO> byRisk = Comparator
                .comparingInt(AuditObjectRiskVO::getRiskScore).reversed()
                .thenComparing(Comparator.comparingLong(AuditObjectRiskVO::getNum).reversed());
        candidates.sort(byRisk);

        List<AuditObjectRiskVO> top = new ArrayList<>(
                candidates.subList(0, Math.min(RISK_LIMIT, candidates.size())));
        // 仅对最终展示的对象解析关联账号，避免为整个候选池逐条查用户表
        for (AuditObjectRiskVO row : top) {
            row.setAccount(accountOfTarget(row.getTarget()));
        }

        AuditObjectRiskListVO vo = new AuditObjectRiskListVO();
        vo.setRangeLabel(startDay + " 至 " + endDay);
        vo.setCandidateCount(candidates.size());
        vo.setHighCount(high);
        vo.setMediumCount(medium);
        vo.setObjects(top);
        vo.setNote("风险分 = 失败比 40% + 夜间占比 20% + 越权关联 20% + 高频变更 20%；各维度按系统阈值归一（夜间 "
                + hourLabel(thresholds.getNightStart()) + " — " + hourLabel(thresholds.getNightEnd())
                + "，失败率预警线 " + thresholds.getFailRate() + "%，高频为对象操作均值 "
                + thresholds.getFrequentFactor() + " 倍）；越权关联取该对象在「用户授权」模块的失败记录；候选池为区间内操作次数前 "
                + RISK_CANDIDATE_LIMIT + " 个对象，按风险分取前 " + RISK_LIMIT
                + "；处置状态可按未处置、待跟进、已核查、误报筛选，处置登记写入审计留痕。");
        return vo;
    }

    @Override
    public AuditOperatorBaselineListVO operatorBaseline(String keyword, String module, String username,
                                                        String result, String startDate, String endDate) {
        LocalDate today = LocalDate.now();
        LocalDate startDay = parseDate(startDate, today.minusDays(TREND_DAYS - 1L));
        LocalDate endDay = parseDate(endDate, today);
        if (startDay.isAfter(endDay)) {
            throw new BizException("开始日期不能晚于结束日期");
        }

        AuditThresholdVO thresholds = thresholds();
        AuditInsightQuery query = buildQuery(keyword, module, username, result, startDay, endDay, thresholds);
        List<AuditOperatorProfileRowVO> candidates = new ArrayList<>(safe(
                auditInsightMapper.selectOperatorProfileRows(query, thresholds.getNightStart(),
                        thresholds.getNightEnd(), BASELINE_CANDIDATE_LIMIT)));
        candidates.removeIf(row -> row.getUsername() == null || row.getUsername().isBlank());

        AuditSummaryVO summary = auditInsightMapper.selectSummary(query);
        long total = summary == null ? 0 : summary.getTotal();
        long operators = summary == null ? 0 : summary.getOperatorCount();
        long failCount = summary == null ? 0 : summary.getFailCount();
        long nightCount = summary == null ? 0 : summary.getNightCount();
        AuditBaselineVO baseline = new AuditBaselineVO();
        baseline.setTotal(total);
        baseline.setOperatorCount(operators);
        baseline.setFailCount(failCount);
        baseline.setFailRate(percent(failCount, total));
        baseline.setNightRate(percent(nightCount, total));
        baseline.setAvgOps(operators == 0 ? 0 : Math.round(total * 10.0 / operators) / 10.0);

        List<String> names = candidates.stream().map(AuditOperatorProfileRowVO::getUsername).toList();
        Map<String, List<AuditOperatorHourRowVO>> hourIndex = new HashMap<>();
        Map<String, List<AuditOperatorModuleRowVO>> moduleIndex = new HashMap<>();
        if (!names.isEmpty()) {
            for (AuditOperatorHourRowVO row : safe(auditInsightMapper.selectOperatorHourRows(query, names))) {
                hourIndex.computeIfAbsent(row.getUsername(), key -> new ArrayList<>()).add(row);
            }
            for (AuditOperatorModuleRowVO row : safe(auditInsightMapper.selectOperatorModuleRows(query, names))) {
                moduleIndex.computeIfAbsent(row.getUsername(), key -> new ArrayList<>()).add(row);
            }
        }

        double baselineFailRate = total <= 0 ? 0 : failCount * 100.0 / total;
        double baselineNightRate = total <= 0 ? 0 : nightCount * 100.0 / total;
        int failLine = (int) Math.round(Math.max(baselineFailRate * 2, thresholds.getFailRate()));
        int nightLine = (int) Math.round(Math.max(baselineNightRate * 2, BASELINE_MIN_NIGHT_LINE));

        List<AuditOperatorBaselineVO> rows = new ArrayList<>();
        long high = 0;
        long medium = 0;
        for (AuditOperatorProfileRowVO candidate : candidates) {
            AuditOperatorBaselineVO row = operatorBaselineRow(candidate, baseline, thresholds,
                    failLine, nightLine, total, hourIndex.get(candidate.getUsername()),
                    moduleIndex.get(candidate.getUsername()));
            if ("high".equals(row.getDeviationLevel())) {
                high++;
            } else if ("medium".equals(row.getDeviationLevel())) {
                medium++;
            }
            rows.add(row);
        }

        Comparator<AuditOperatorBaselineVO> byDeviation = Comparator
                .comparingInt(AuditOperatorBaselineVO::getDeviationScore).reversed()
                .thenComparing(Comparator.comparingLong(AuditOperatorBaselineVO::getNum).reversed());
        rows.sort(byDeviation);

        AuditOperatorBaselineListVO vo = new AuditOperatorBaselineListVO();
        vo.setRangeLabel(startDay + " 至 " + endDay);
        vo.setBaseline(baseline);
        vo.setCandidateCount(candidates.size());
        vo.setHighCount(high);
        vo.setMediumCount(medium);
        vo.setOperators(new ArrayList<>(rows.subList(0, Math.min(BASELINE_LIMIT, rows.size()))));
        vo.setNote("基线取同一筛选条件下的区间整体（失败率 " + baseline.getFailRate() + "%，夜间占比 "
                + baseline.getNightRate() + "%，人均操作 " + baseline.getAvgOps() + " 次）；偏离分 = 失败率 35%"
                + " + 夜间占比 25% + 越权关联 20% + 操作量 20%，失败率以基线 2 倍与预警线 "
                + thresholds.getFailRate() + "% 取大、夜间占比以基线 2 倍与 " + BASELINE_MIN_NIGHT_LINE
                + "% 取大为满分参考，越权被拒命中即满分，操作量按高频倍数 "
                + thresholds.getFrequentFactor() + " 倍折算；候选池为区间内操作次数前 "
                + BASELINE_CANDIDATE_LIMIT + " 个账号，按偏离分取前 " + BASELINE_LIMIT
                + "；常用时段取操作最多的 2 个小时，仅统计操作日志、不含登录记录。");
        return vo;
    }

    /**
     * 单账号偏离画像：四个维度按满分参考归一后加权，并输出命中原因、常用时段与主要模块。
     */
    private AuditOperatorBaselineVO operatorBaselineRow(AuditOperatorProfileRowVO candidate,
                                                        AuditBaselineVO baseline,
                                                        AuditThresholdVO thresholds,
                                                        int failLine, int nightLine, long total,
                                                        List<AuditOperatorHourRowVO> hours,
                                                        List<AuditOperatorModuleRowVO> modules) {
        long num = candidate.getNum();
        int failRate = percent(candidate.getFailCount(), num);
        int nightRate = percent(candidate.getNightCount(), num);
        double ratio = baseline.getAvgOps() > 0 ? num / baseline.getAvgOps() : 0;
        int failIndex = failLine <= 0 ? 0 : Math.min(100, failRate * 100 / failLine);
        int nightIndex = Math.min(100, nightRate * 100 / Math.max(nightLine, 1));
        int deniedIndex = candidate.getDeniedCount() > 0 ? 100 : 0;
        int volumeIndex = (int) Math.min(100,
                Math.round(ratio * 100 / Math.max(thresholds.getFrequentFactor(), 1)));
        int score = (int) Math.round(failIndex * 0.35 + nightIndex * 0.25
                + deniedIndex * 0.2 + volumeIndex * 0.2);

        AuditOperatorBaselineVO row = new AuditOperatorBaselineVO();
        row.setUsername(candidate.getUsername());
        row.setNum(num);
        row.setFailCount(candidate.getFailCount());
        row.setFailRate(failRate);
        row.setNightCount(candidate.getNightCount());
        row.setNightRate(nightRate);
        row.setDeniedCount(candidate.getDeniedCount());
        row.setModuleCount(candidate.getModuleCount());
        row.setOpsShare(percent(num, total));
        row.setOpsRatio(Math.round(ratio * 10) / 10.0);
        row.setDeviationScore(score);
        row.setDeviationLevel(score >= RISK_HIGH ? "high" : score >= RISK_MEDIUM ? "medium" : "low");

        List<AuditOperatorModuleRowVO> moduleRows = new ArrayList<>(safe(modules));
        moduleRows.sort(Comparator.comparingLong(AuditOperatorModuleRowVO::getNum).reversed());
        if (!moduleRows.isEmpty()) {
            AuditOperatorModuleRowVO top = moduleRows.get(0);
            row.setTopModule(top.getModule());
            row.setTopModuleShare(percent(top.getNum(), num));
        }

        List<AuditOperatorHourRowVO> hourRows = new ArrayList<>(safe(hours));
        hourRows.sort(Comparator.comparingLong(AuditOperatorHourRowVO::getNum).reversed());
        row.setTopHours(hourRows.stream().limit(2).map(item -> hourLabel(item.getHour())).toList());

        List<String> reasons = new ArrayList<>();
        if (failRate > 0 && failRate > baseline.getFailRate()) {
            reasons.add("失败率 " + failRate + "%（基线 " + baseline.getFailRate()
                    + "%，预警线 " + thresholds.getFailRate() + "%）");
        }
        if (candidate.getNightCount() > 0 && nightRate > baseline.getNightRate()) {
            reasons.add("夜间操作 " + candidate.getNightCount() + " 次，占比 " + nightRate
                    + "%（基线 " + baseline.getNightRate() + "%）");
        }
        if (candidate.getDeniedCount() > 0) {
            reasons.add("越权授予被拒 " + candidate.getDeniedCount() + " 次");
        }
        if (ratio >= thresholds.getFrequentFactor()) {
            reasons.add("操作 " + num + " 次，为人均 " + String.format(Locale.ROOT, "%.1f", ratio) + " 倍");
        }
        if (reasons.isEmpty()) {
            reasons.add("区间内未偏离整体基线");
        }
        row.setReasons(reasons);
        row.setAdvice(deviationAdvice(row.getDeviationLevel()));
        return row;
    }

    private String deviationAdvice(String level) {
        if ("high".equals(level)) {
            return "优先核查：调取该账号行为时间线与登录记录，确认高频、夜间与失败操作是否在计划内";
        }
        if ("medium".equals(level)) {
            return "建议抽查：核对该账号近期失败与夜间操作对应的业务单据";
        }
        return "维持观察：行为分布与区间基线接近";
    }

    /**
     * 处置筛选值：空表示全部，NONE 表示未处置，其余限定为三种处置状态。
     */
    private String parseDisposalFilter(String disposal) {
        String value = blankToNull(disposal);
        if (value == null) {
            return null;
        }
        String status = value.toUpperCase(Locale.ROOT);
        if (DISPOSAL_NONE.equals(status) || AuditDisposalService.validStatus(status)) {
            return status;
        }
        throw new BizException("处置状态仅支持未处置、待跟进、已核查或误报");
    }

    /**
     * 回显处置信息：一次读取全部处置记录，按模块 + 对象在内存中匹配，未登记按未处置展示。
     */
    private void annotateDisposal(List<AuditObjectRiskVO> rows) {
        if (rows.isEmpty()) {
            return;
        }
        Map<String, SysAuditDisposal> index = new HashMap<>();
        for (SysAuditDisposal record : safe(auditDisposalMapper.selectList(null))) {
            index.put(disposalKey(record.getModule(), record.getTarget()), record);
        }
        for (AuditObjectRiskVO row : rows) {
            SysAuditDisposal record = index.get(disposalKey(row.getModule(), row.getTarget()));
            row.setDisposalId(record == null ? null : record.getId());
            row.setDisposalStatus(record == null ? null : record.getStatus());
            row.setDisposalStatusLabel(record == null ? "未处置"
                    : AuditDisposalService.statusLabel(record.getStatus()));
            row.setDisposalRemark(record == null ? null : record.getRemark());
            row.setDisposalHandler(record == null ? null : record.getHandler());
            row.setDisposalHandleTime(record == null ? null : record.getHandleTime());
        }
    }

    private String disposalKey(String module, String target) {
        return module + "\u0001" + target;
    }

    /**
     * 四维归一加权：失败比对齐失败率预警线、夜间占比按 50% 封顶、越权关联命中即满分、
     * 高频按对象操作均值倍数折算，最终风险分保留整数。
     */
    private void scoreObjectRisk(AuditObjectRiskVO row, double average, AuditThresholdVO thresholds) {
        long num = row.getNum();
        int failRate = percent(row.getFailCount(), num);
        int nightRate = percent(row.getNightCount(), num);
        int failIndex = Math.min(100, failRate * 100 / Math.max(thresholds.getFailRate(), 1));
        int nightIndex = Math.min(100, nightRate * 2);
        int deniedIndex = row.getDeniedCount() > 0 ? 100 : 0;
        double ratio = average > 0 ? num / average : 0;
        int frequentIndex = (int) Math.min(100,
                Math.round(ratio * 100 / Math.max(thresholds.getFrequentFactor(), 1)));
        int score = (int) Math.round(failIndex * 0.4 + nightIndex * 0.2 + deniedIndex * 0.2
                + frequentIndex * 0.2);

        row.setFailRate(failRate);
        row.setNightRate(nightRate);
        row.setNumRatio(Math.round(ratio * 10) / 10.0);
        row.setRiskScore(score);
        row.setRiskLevel(score >= RISK_HIGH ? "high" : score >= RISK_MEDIUM ? "medium" : "low");

        List<String> reasons = new ArrayList<>();
        if (failRate > 0) {
            reasons.add("失败率 " + failRate + "%（预警线 " + thresholds.getFailRate() + "%）");
        }
        if (row.getNightCount() > 0) {
            reasons.add("夜间操作 " + row.getNightCount() + " 次，占比 " + nightRate + "%");
        }
        if (row.getDeniedCount() > 0) {
            reasons.add("越权授予被拒 " + row.getDeniedCount() + " 次");
        }
        if (ratio >= thresholds.getFrequentFactor()) {
            reasons.add("操作 " + num + " 次，为对象均值 "
                    + String.format(Locale.ROOT, "%.1f", ratio) + " 倍");
        }
        if (reasons.isEmpty()) {
            reasons.add("区间内未命中失败、夜间与越权条件");
        }
        row.setReasons(reasons);
        row.setAdvice(riskAdvice(row.getRiskLevel()));
    }

    private String riskAdvice(String level) {
        if ("high".equals(level)) {
            return "优先核查：调取该对象操作明细与关联账号登录记录，确认失败原因与夜间操作授权依据";
        }
        if ("medium".equals(level)) {
            return "建议抽查：核对近期失败操作与夜间时段是否属于计划外变更";
        }
        return "纳入常规巡检：当前未命中阈值，无需立即处置";
    }

    @Override
    public AuditAttentionVO attention(String startDate, String endDate) {
        AuditAnalysisVO analysis = analysis(null, null, null, null, startDate, endDate);
        AuditAnomaliesVO anomalies = anomalies(startDate, endDate);
        AuditSummaryVO summary = analysis.getSummary();
        AuditThresholdVO thresholds = analysis.getThresholds();

        List<AuditAttentionItemVO> items = new ArrayList<>();

        double failRate = summary.getTotal() == 0 ? 0 : summary.getFailCount() * 100.0 / summary.getTotal();
        boolean failHit = summary.getTotal() > 0 && failRate >= thresholds.getFailRate();
        items.add(attentionItem("failRate", failHit ? "high" : "info", failHit, "失败率超预警线",
                summary.getFailCount(), rateLabel(failRate) + "（预警线 " + thresholds.getFailRate() + "%）",
                failHit ? "失败集中在登录认证与越权访问，建议逐条核对失败明细" : "当前失败率低于预警线",
                "FILTER_RESULT", "FAIL", "筛出失败明细"));

        boolean deniedHit = summary.getDeniedGrantCount() > 0;
        items.add(attentionItem("denied", deniedHit ? "high" : "info", deniedHit, "越权授予被拒",
                summary.getDeniedGrantCount(), "命中条件：受保护角色授予被拒至少 1 起",
                deniedHit ? "服务端已拒绝并留痕，请核对授权人与目标角色" : "区间内无越权授予尝试",
                "FILTER_DENIED", "", "筛出授权被拒"));

        boolean nightHit = summary.getNightCount() > 0;
        items.add(attentionItem("night", nightHit ? "medium" : "info", nightHit, "夜间时段操作",
                summary.getNightCount(), "夜间时段 " + padHour(thresholds.getNightStart()) + ":00 — "
                        + padHour(thresholds.getNightEnd()) + ":00",
                nightHit ? "夜间操作需人工确认是否为计划内运维，可结合操作人与对象核查" : "夜间时段无操作",
                "NONE", "", ""));

        boolean frequentHit = !anomalies.getFrequentOperators().isEmpty();
        String topOperator = frequentHit ? anomalies.getFrequentOperators().get(0).getName() : "";
        items.add(attentionItem("frequent", frequentHit ? "medium" : "info", frequentHit, "高频操作人",
                anomalies.getFrequentOperators().size(), "判定：达到人均 " + thresholds.getFrequentFactor()
                        + " 倍且不少于 " + thresholds.getFrequentMin() + " 次",
                frequentHit ? "优先核查 " + topOperator + " 的操作明细与对象分布" : "区间内无高频操作人",
                "FILTER_OPERATOR", topOperator, "筛出该操作人明细"));

        boolean failedLoginHit = anomalies.getFailedLoginTotal() > 0;
        String failedTop = failedLoginHit && !anomalies.getFailedLoginTop().isEmpty()
                ? anomalies.getFailedLoginTop().get(0).getName() : "";
        items.add(attentionItem("failedLogin", failedLoginHit ? "medium" : "info", failedLoginHit, "失败登录",
                anomalies.getFailedLoginTotal(), "来源 sys_login_log，按账号聚合失败次数",
                failedLoginHit ? "点击查看该账号的登录核查与行为时间线" : "区间内无失败登录",
                "LOGIN_CHECK", failedTop, "查看登录核查"));

        boolean exportHit = summary.getExportCount() > 0;
        items.add(attentionItem("export", "info", exportHit, "导出操作留痕",
                summary.getExportCount(), "导出操作全部留痕，命中即提示核查",
                exportHit ? "导出行为已记录，可按关键字筛出导出明细" : "区间内无导出操作",
                "FILTER_KEYWORD", "导出", "筛出导出明细"));

        items.sort(Comparator.comparing((AuditAttentionItemVO item) -> item.isHit()).reversed()
                .thenComparingInt(item -> attentionRank(item.getLevel())));
        long hitCount = items.stream().filter(AuditAttentionItemVO::isHit).count();

        AuditAttentionVO vo = new AuditAttentionVO();
        vo.setRangeLabel(analysis.getRangeLabel());
        vo.setHitCount(hitCount);
        vo.setItems(items);
        vo.setNote("阈值统一取自系统参数：夜间 " + padHour(thresholds.getNightStart()) + ":00 — "
                + padHour(thresholds.getNightEnd()) + ":00；高频为人均 " + thresholds.getFrequentFactor()
                + " 倍且不少于 " + thresholds.getFrequentMin() + " 次；失败率预警线 "
                + thresholds.getFailRate() + "%。命中 " + hitCount + " 项，点击命中项可筛出对应明细。");
        return vo;
    }

    private AuditAttentionItemVO attentionItem(String key, String level, boolean hit, String title, long value,
                                               String condition, String hint, String action,
                                               String actionParam, String actionLabel) {
        AuditAttentionItemVO item = new AuditAttentionItemVO();
        item.setKey(key);
        item.setLevel(level);
        item.setHit(hit);
        item.setTitle(title);
        item.setValue(value);
        item.setCondition(condition);
        item.setHint(hint);
        item.setAction(action);
        item.setActionParam(actionParam);
        item.setActionLabel(actionLabel);
        return item;
    }

    private int attentionRank(String level) {
        if ("high".equals(level)) {
            return 0;
        }
        return "medium".equals(level) ? 1 : 2;
    }

    private String rateLabel(double rate) {
        double rounded = Math.round(rate * 10) / 10.0;
        return (rounded == Math.rint(rounded) ? String.valueOf((long) rounded) : String.valueOf(rounded)) + "%";
    }

    private String padHour(int hour) {
        return hour < 10 ? "0" + hour : String.valueOf(hour);
    }

    /**
     * 仅对 sys_user#id 形式的对象解析关联账号，避免把票据、用例编号等误当账号。
     */
    private String accountOfTarget(String target) {
        java.util.regex.Matcher matcher = USER_TARGET.matcher(target);
        if (!matcher.matches()) {
            return null;
        }
        try {
            return auditInsightMapper.selectUsernameById(Long.parseLong(matcher.group(1)));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public AuditReportVO report(String keyword, String module, String username, String result,
                                String startDate, String endDate) {
        AuditAnalysisVO analysis = analysis(keyword, module, username, result, startDate, endDate);
        AuditAnomaliesVO anomalies = anomalies(startDate, endDate);
        String generatedAt = LocalDateTime.now().format(TIME);
        String html = reportHtml(analysis, anomalies, generatedAt);

        AuditReportVO vo = new AuditReportVO();
        vo.setTitle("审计摘要报告");
        vo.setRangeLabel(analysis.getRangeLabel());
        vo.setGeneratedAt(generatedAt);
        vo.setHtml(html);

        auditService.record("操作日志", "生成审计摘要", "sys_audit_log", "SUCCESS",
                "统计区间：" + analysis.getRangeLabel());

        LocalDate today = LocalDate.now();
        vo.setArchiveId(auditReportArchiveService.record(blankToNull(keyword), blankToNull(module),
                blankToNull(username), blankToNull(result),
                parseDate(startDate, today.minusDays(TREND_DAYS - 1L)), parseDate(endDate, today),
                analysis, html));
        return vo;
    }

    @Override
    public AuditThresholdVO thresholds() {
        Map<String, String> values = new HashMap<>();
        for (SysParam param : safe(sysParamMapper.selectParams(THRESHOLD_KEYS))) {
            if (param.getParamKey() != null && param.getParamValue() != null) {
                values.put(param.getParamKey(), param.getParamValue().trim());
            }
        }
        AuditThresholdVO vo = new AuditThresholdVO();
        vo.setNightStart(intValue(values.get("audit.night.start"), DEFAULT_NIGHT_START, 0, 23));
        vo.setNightEnd(intValue(values.get("audit.night.end"), DEFAULT_NIGHT_END, 0, 23));
        vo.setFrequentFactor(intValue(values.get("audit.frequent.factor"), DEFAULT_FREQUENT_FACTOR, 1, 100));
        vo.setFrequentMin(intValue(values.get("audit.frequent.min"), DEFAULT_FREQUENT_MIN, 1, 10000));
        vo.setFailRate(intValue(values.get("audit.fail.rate"), DEFAULT_FAIL_RATE, 1, 100));
        vo.setNote("夜间时段 " + hourLabel(vo.getNightStart()) + " — " + hourLabel(vo.getNightEnd())
                + "；高频为操作次数达到人均 " + vo.getFrequentFactor() + " 倍且不少于 "
                + vo.getFrequentMin() + " 次；失败率预警线 " + vo.getFailRate() + "%。");
        return vo;
    }

    @Override
    public AuditExportFile exportCsv(String keyword, String module, String username, String result,
                                     String startDate, String endDate, String scope, Integer hour) {
        String exportScope = blankToNull(scope) == null ? AuditExportService.SCOPE_ALL
                : scope.trim().toUpperCase(Locale.ROOT);
        if (!AuditExportService.SCOPE_ALL.equals(exportScope)
                && !AuditExportService.SCOPE_FAIL.equals(exportScope)
                && !AuditExportService.SCOPE_NIGHT.equals(exportScope)) {
            throw new BizException("导出范围仅支持全部、仅失败或仅非工作时间");
        }
        if (hour != null && (hour < 0 || hour > 23)) {
            throw new BizException("时段应为 0—23 时");
        }
        LocalDate today = LocalDate.now();
        LocalDate startDay = parseDate(startDate, today.minusDays(TREND_DAYS - 1L));
        LocalDate endDay = parseDate(endDate, today);
        if (startDay.isAfter(endDay)) {
            throw new BizException("开始日期不能晚于结束日期");
        }
        AuditInsightQuery query = buildQuery(keyword, module, username, result, startDay, endDay, thresholds());
        query.setHour(hour);
        if (AuditExportService.SCOPE_FAIL.equals(exportScope)) {
            query.setResult("FAIL");
        }
        if (AuditExportService.SCOPE_NIGHT.equals(exportScope)) {
            query.setNightOnly(true);
        }
        List<SysAuditLog> rows = auditInsightMapper.selectRows(query, EXPORT_LIMIT);

        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("日志ID,操作时间,操作人,模块,动作,操作对象,结果,IP,详情,上一条哈希,本条哈希\n");
        long exported = 0;
        for (SysAuditLog row : rows) {
            csv.append(row.getId() == null ? "" : row.getId()).append(',')
                    .append(cell(row.getCreateTime() == null ? null : row.getCreateTime().format(TIME))).append(',')
                    .append(cell(row.getUsername())).append(',')
                    .append(cell(row.getModule())).append(',')
                    .append(cell(row.getAction())).append(',')
                    .append(cell(row.getTarget())).append(',')
                    .append(cell(row.getResult())).append(',')
                    .append(cell(row.getIp())).append(',')
                    .append(cell(row.getDetail())).append(',')
                    .append(cell(row.getPrevHash())).append(',')
                    .append(cell(row.getHash())).append('\n');
            exported++;
        }
        csv.append('\n');
        csv.append("导出范围,").append(cell(AuditExportService.scopeLabel(exportScope))).append('\n');
        csv.append("筛选条件,").append(cell(conditionLabel(query, startDay, endDay))).append('\n');
        csv.append("导出条数,").append(exported).append('\n');

        String condition = conditionLabel(query, startDay, endDay);
        String fileName = "审计日志-" + (AuditExportService.SCOPE_ALL.equals(exportScope)
                ? "" : AuditExportService.scopeLabel(exportScope) + "-") + today + ".csv";
        auditService.record("操作日志", "导出审计日志", "sys_audit_log", "SUCCESS",
                "导出范围：" + AuditExportService.scopeLabel(exportScope) + "；筛选条件：" + condition
                        + "；导出条数：" + exported);
        auditExportService.record(query, exportScope, startDay, endDay, exported, fileName);

        AuditExportFile file = new AuditExportFile();
        file.setContent(csv.toString().getBytes(StandardCharsets.UTF_8));
        file.setFileName(fileName);
        file.setRowCount(exported);
        file.setConditionText(condition);
        return file;
    }

    private List<WorkbenchBarVO> bars(List<WorkbenchDayCountVO> rows, LocalDate from, LocalDate to) {
        Map<LocalDate, WorkbenchDayCountVO> indexed = new HashMap<>();
        for (WorkbenchDayCountVO row : rows) {
            if (row.getDay() != null) {
                indexed.put(row.getDay(), row);
            }
        }
        List<WorkbenchBarVO> list = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            WorkbenchDayCountVO row = indexed.get(day);
            WorkbenchBarVO bar = new WorkbenchBarVO();
            bar.setLabel(String.format(Locale.ROOT, "%02d-%02d", day.getMonthValue(), day.getDayOfMonth()));
            bar.setNum(row == null ? 0 : row.getNum());
            bar.setExtra(row == null ? 0 : row.getExtra());
            list.add(bar);
        }
        return list;
    }

    private List<WorkbenchBarVO> hourStats(List<AuditHourRowVO> rows) {
        Map<Integer, AuditHourRowVO> indexed = new HashMap<>();
        if (rows != null) {
            for (AuditHourRowVO row : rows) {
                if (row.getHour() != null) {
                    indexed.put(row.getHour(), row);
                }
            }
        }
        List<WorkbenchBarVO> list = new ArrayList<>();
        for (int hour = 0; hour < HOURS; hour++) {
            AuditHourRowVO row = indexed.get(hour);
            WorkbenchBarVO bar = new WorkbenchBarVO();
            bar.setLabel(String.format(Locale.ROOT, "%02d", hour));
            bar.setNum(row == null ? 0 : row.getNum());
            bar.setExtra(row == null ? 0 : row.getExtra());
            list.add(bar);
        }
        return list;
    }

    private List<WorkbenchKVVO> frequentOperators(AuditSummaryVO summary, List<WorkbenchKVVO> rows,
                                                  AuditThresholdVO thresholds) {
        if (rows == null || rows.isEmpty() || summary == null || summary.getOperatorCount() <= 0) {
            return new ArrayList<>();
        }
        double average = summary.getTotal() * 1.0 / summary.getOperatorCount();
        long threshold = Math.max(thresholds.getFrequentMin(),
                (long) Math.ceil(average * thresholds.getFrequentFactor()));
        List<WorkbenchKVVO> list = new ArrayList<>();
        for (WorkbenchKVVO row : rows) {
            if (row.getNum() >= threshold) {
                list.add(row);
            }
        }
        return list;
    }

    private List<WorkbenchKVVO> percentify(List<WorkbenchKVVO> rows) {
        if (rows == null) {
            return new ArrayList<>();
        }
        long max = rows.stream().mapToLong(WorkbenchKVVO::getNum).max().orElse(0);
        for (WorkbenchKVVO row : rows) {
            row.setPercent(percent(row.getNum(), max));
        }
        return rows;
    }

    private List<WorkbenchKVVO> resultStats(AuditSummaryVO summary) {
        List<WorkbenchKVVO> list = new ArrayList<>();
        list.add(kv("成功", summary.getSuccessCount(), percent(summary.getSuccessCount(), summary.getTotal())));
        list.add(kv("失败", summary.getFailCount(), percent(summary.getFailCount(), summary.getTotal())));
        return list;
    }

    private WorkbenchKVVO kv(String name, long num, int percent) {
        WorkbenchKVVO vo = new WorkbenchKVVO();
        vo.setName(name);
        vo.setNum(num);
        vo.setPercent(percent);
        return vo;
    }

    private String chainNote(AuditHashRowVO previous, AuditHashRowVO next,
                             boolean prevMatches, Boolean nextMatches) {
        StringBuilder note = new StringBuilder();
        if (previous == null) {
            note.append(prevMatches ? "当前为最早一条记录，prev_hash=GENESIS 校验通过"
                    : "当前为最早一条记录，但 prev_hash 不是 GENESIS，链首异常");
        } else {
            note.append("上一条 #").append(previous.getId()).append(" 的 hash ")
                    .append(prevMatches ? "与当前 prev_hash 一致" : "与当前 prev_hash 不一致");
        }
        note.append("；");
        if (next == null) {
            note.append("当前为最后一条记录，无后继可比对");
        } else {
            note.append("下一条 #").append(next.getId()).append(" 的 prev_hash ")
                    .append(Boolean.TRUE.equals(nextMatches) ? "与当前 hash 一致" : "与当前 hash 不一致");
        }
        note.append("。仅做链式关系比对，日志时间无小数秒，不复算内容哈希。");
        return note.toString();
    }

    private String conditionLabel(AuditInsightQuery query, LocalDate startDay, LocalDate endDay) {
        List<String> parts = new ArrayList<>();
        if (query.getKeyword() != null) {
            parts.add("关键字=" + query.getKeyword());
        }
        if (query.getModule() != null) {
            parts.add("模块=" + query.getModule());
        }
        if (query.getUsername() != null) {
            parts.add("操作人=" + query.getUsername());
        }
        if (query.getResult() != null) {
            parts.add("结果=" + query.getResult());
        }
        if (query.getNightOnly() != null) {
            parts.add("范围=仅非工作时间");
        }
        if (query.getHour() != null) {
            parts.add("时段=" + String.format(Locale.ROOT, "%02d:00", query.getHour()));
        }
        parts.add("区间=" + startDay + " 至 " + endDay);
        return String.join("；", parts);
    }

    private String cell(String value) {
        if (value == null) {
            return "";
        }
        String text = value.replace("\"", "\"\"");
        if (text.contains(",") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text + "\"";
        }
        return text;
    }

    private AuditInsightQuery buildQuery(String keyword, String module, String username, String result,
                                         LocalDate startDay, LocalDate endDay, AuditThresholdVO thresholds) {
        AuditInsightQuery query = new AuditInsightQuery();
        query.setKeyword(blankToNull(keyword));
        query.setModule(blankToNull(module));
        query.setUsername(blankToNull(username));
        query.setResult(blankToNull(result));
        query.setStart(startDay.atStartOfDay());
        query.setEnd(endDay.atTime(LocalTime.MAX));
        query.setNightStart(thresholds.getNightStart());
        query.setNightEnd(thresholds.getNightEnd());
        return query;
    }

    private AuditInsightQuery rangeQuery(AuditInsightQuery source, LocalDate startDay, LocalDate endDay) {
        AuditInsightQuery query = new AuditInsightQuery();
        query.setKeyword(source.getKeyword());
        query.setModule(source.getModule());
        query.setUsername(source.getUsername());
        query.setResult(source.getResult());
        query.setStart(startDay.atStartOfDay());
        query.setEnd(endDay.atTime(LocalTime.MAX));
        query.setNightStart(source.getNightStart());
        query.setNightEnd(source.getNightEnd());
        return query;
    }

    private int percent(long num, long total) {
        if (total <= 0) {
            return 0;
        }
        return (int) Math.round(num * 100.0 / total);
    }

    private LocalDate parseDate(String date, LocalDate fallback) {
        if (date == null || date.isBlank()) {
            return fallback;
        }
        try {
            return LocalDate.parse(date.trim());
        } catch (DateTimeParseException e) {
            throw new BizException("日期格式应为 yyyy-MM-dd");
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String requireUsername(String username) {
        String account = blankToNull(username);
        if (account == null) {
            throw new BizException("账号不能为空");
        }
        return account;
    }

    private AuditTimelineEventVO event(String type, Long id, LocalDateTime time, String module, String action,
                                       String target, String result, String ip, String detail) {
        AuditTimelineEventVO vo = new AuditTimelineEventVO();
        vo.setType(type);
        vo.setId(id);
        vo.setTime(time);
        vo.setModule(module);
        vo.setAction(action);
        vo.setTarget(target);
        vo.setResult(result);
        vo.setIp(ip);
        vo.setDetail(detail);
        return vo;
    }

    private <T> List<T> safe(List<T> rows) {
        return rows == null ? new ArrayList<>() : rows;
    }

    private int intValue(String raw, int fallback, int min, int max) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            return Math.max(min, Math.min(max, value));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private String hourLabel(int hour) {
        return String.format(Locale.ROOT, "%02d:00", hour);
    }

    /**
     * 自包含 HTML 报告：样式内联、数据全部转义，前端只做预览与下载。
     */
    private String reportHtml(AuditAnalysisVO analysis, AuditAnomaliesVO anomalies, String generatedAt) {
        AuditSummaryVO summary = analysis.getSummary();
        AuditSummaryVO previous = analysis.getPreviousSummary();
        AuditThresholdVO threshold = analysis.getThresholds();
        long total = summary == null ? 0 : summary.getTotal();
        long failRate = percent(summary == null ? 0 : summary.getFailCount(), total);

        StringBuilder html = new StringBuilder(4096);
        html.append("<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"UTF-8\">")
                .append("<title>审计摘要报告</title><style>")
                .append("body{font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',sans-serif;margin:0;padding:28px;background:#f5f7fb;color:#1f2937;}")
                .append(".sheet{max-width:900px;margin:0 auto;background:#fff;border-radius:12px;padding:26px 30px;box-shadow:0 2px 10px rgba(16,24,40,.08);}")
                .append("h1{font-size:22px;margin:0 0 6px}h2{font-size:15px;margin:24px 0 10px;padding-left:8px;border-left:3px solid #2e7fc4}")
                .append(".meta{font-size:12px;color:#6b7280}")
                .append(".kpis{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:10px;margin-top:14px}")
                .append(".kpi{background:#f7fafd;border-radius:8px;padding:10px 12px}")
                .append(".kpi b{display:block;font-size:20px;color:#155f8c;font-variant-numeric:tabular-nums}")
                .append(".kpi span{font-size:11px;color:#8a97a6}")
                .append("table{width:100%;border-collapse:collapse;font-size:12.5px;margin-bottom:8px}")
                .append("th,td{border-bottom:1px solid #eef2f7;padding:6px 8px;text-align:left}")
                .append("th{color:#6b7280;font-weight:500;background:#fafcff}")
                .append(".note{margin-top:16px;font-size:11.5px;color:#8a97a6;line-height:1.8}")
                .append(".risk{color:#a32d2d;font-weight:600}")
                .append("</style></head><body><div class=\"sheet\">");

        html.append("<h1>审计摘要报告</h1><div class=\"meta\">统计区间 ")
                .append(escapeHtml(analysis.getRangeLabel()))
                .append(" · 生成时间 ").append(escapeHtml(generatedAt))
                .append(" · 数据来源 sys_audit_log / sys_login_log</div>");

        html.append("<h2>一、规模概览</h2><div class=\"kpis\">");
        kpi(html, "日志总数", total);
        kpi(html, "成功操作", summary == null ? 0 : summary.getSuccessCount());
        kpi(html, "失败操作", summary == null ? 0 : summary.getFailCount());
        kpi(html, "操作人", summary == null ? 0 : summary.getOperatorCount());
        kpi(html, "行为域", summary == null ? 0 : summary.getModuleCount());
        kpi(html, "非工作时间", summary == null ? 0 : summary.getNightCount());
        kpi(html, "导出操作", summary == null ? 0 : summary.getExportCount());
        kpi(html, "越权授予被拒", summary == null ? 0 : summary.getDeniedGrantCount());
        html.append("</div>");

        html.append("<h2>二、环比与失败率</h2>")
                .append("<table><thead><tr><th>指标</th><th>当前区间</th><th>上一区间</th><th>变化</th></tr></thead><tbody>");
        row(html, "日志总数", total, previous == null ? 0 : previous.getTotal());
        row(html, "失败操作", summary == null ? 0 : summary.getFailCount(),
                previous == null ? 0 : previous.getFailCount());
        row(html, "操作人", summary == null ? 0 : summary.getOperatorCount(),
                previous == null ? 0 : previous.getOperatorCount());
        html.append("</tbody></table><div class=\"note\">失败率 ").append(failRate).append("%");
        if (threshold != null && failRate >= threshold.getFailRate()) {
            html.append("，<span class=\"risk\">已超过预警线 ").append(threshold.getFailRate()).append("%</span>");
        }
        html.append("；上一区间 ").append(escapeHtml(analysis.getPreviousRangeLabel())).append("。</div>");

        html.append("<h2>三、24 小时分布</h2>")
                .append("<table><thead><tr><th>时段</th><th>日志数</th><th>失败数</th></tr></thead><tbody>");
        for (WorkbenchBarVO bar : safe(analysis.getHourStats())) {
            html.append("<tr><td>").append(escapeHtml(bar.getLabel())).append(":00</td><td>")
                    .append(bar.getNum()).append("</td><td>").append(bar.getExtra()).append("</td></tr>");
        }
        html.append("</tbody></table>");

        html.append("<h2>四、模块分布与操作人 TOP</h2>");
        kvTable(html, "模块", analysis.getModuleStats());
        kvTable(html, "操作人", analysis.getOperatorTop());

        html.append("<h2>五、异常行为核查</h2>");
        kvTable(html, "失败登录", anomalies.getFailedLoginTop());
        kvTable(html, "高频操作人", anomalies.getFrequentOperators());
        kvTable(html, "越权授予被拒", anomalies.getDeniedGrants());
        kvTable(html, "夜间操作", anomalies.getNightOperators());

        html.append("<h2>六、阈值口径</h2><div class=\"note\">")
                .append(escapeHtml(threshold == null ? "" : threshold.getNote()))
                .append("</div><div class=\"note\">本报告由审计工作台按当前筛选条件实时聚合生成，"
                        + "统计口径与页面一致；日志表仅追加写入，不做日志内容复算。</div>");
        html.append("</div></body></html>");
        return html.toString();
    }

    private void kpi(StringBuilder html, String label, long value) {
        html.append("<div class=\"kpi\"><b>").append(value).append("</b><span>")
                .append(escapeHtml(label)).append("</span></div>");
    }

    private void row(StringBuilder html, String label, long current, long previous) {
        long delta = current - previous;
        String change = previous == 0
                ? (current == 0 ? "持平" : "上一区间为 0")
                : (delta == 0 ? "持平" : (delta > 0 ? "+" : "") + percent(delta, previous) + "%");
        html.append("<tr><td>").append(escapeHtml(label)).append("</td><td>").append(current)
                .append("</td><td>").append(previous).append("</td><td>").append(change).append("</td></tr>");
    }

    private void kvTable(StringBuilder html, String label, List<WorkbenchKVVO> rows) {
        html.append("<table><thead><tr><th>").append(escapeHtml(label))
                .append("</th><th>数量</th><th>占比</th></tr></thead><tbody>");
        if (rows == null || rows.isEmpty()) {
            html.append("<tr><td colspan=\"3\">无数据</td></tr>");
        } else {
            for (WorkbenchKVVO row : rows) {
                html.append("<tr><td>").append(escapeHtml(row.getName())).append("</td><td>")
                        .append(row.getNum()).append("</td><td>").append(row.getPercent())
                        .append("%</td></tr>");
            }
        }
        html.append("</tbody></table>");
    }

    private String escapeHtml(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
