package cn.com.css.system.service;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.dto.AuditAnalysisVO;
import cn.com.css.system.dto.AuditAnomaliesVO;
import cn.com.css.system.dto.AuditAttentionVO;
import cn.com.css.system.dto.AuditChainBreakVO;
import cn.com.css.system.dto.AuditCompareSectionVO;
import cn.com.css.system.dto.AuditCompareVO;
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
import cn.com.css.system.dto.AuditReportArchiveVO;
import cn.com.css.system.dto.AuditReportCompareVO;
import cn.com.css.system.dto.AuditReportVO;
import cn.com.css.system.dto.AuditSessionIpVO;
import cn.com.css.system.dto.AuditSummaryVO;
import cn.com.css.system.dto.AuditThresholdVO;
import cn.com.css.system.dto.AuditTimelineVO;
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
import cn.com.css.system.service.impl.AuditInsightServiceImpl;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class AuditInsightServiceTest {

    @Mock
    private AuditInsightMapper auditInsightMapper;

    @Mock
    private AuditService auditService;

    @Mock
    private SysParamMapper sysParamMapper;

    @Mock
    private AuditExportService auditExportService;

    @Mock
    private AuditDisposalMapper auditDisposalMapper;

    @Mock
    private AuditReportArchiveService auditReportArchiveService;

    @InjectMocks
    private AuditInsightServiceImpl auditInsightService;

    @Test
    @DisplayName("未指定日期时按近 7 日口径统计并补齐趋势与时段分布")
    void shouldAnalyzeWithDefaultRange() {
        when(auditInsightMapper.selectSummary(any())).thenReturn(summary(20, 18, 2));
        when(auditInsightMapper.selectDaily(any())).thenReturn(List.of(dayCount(LocalDate.now(), 6, 1)));
        when(auditInsightMapper.selectHourly(any())).thenReturn(List.of(hourCount(10, 3, 1)));
        when(auditInsightMapper.selectModuleStats(any(), anyInt()))
                .thenReturn(List.of(kv("用户管理", 10), kv("角色管理", 5)));
        when(auditInsightMapper.selectOperatorTop(any(), anyInt())).thenReturn(List.of(kv("admin", 12)));

        AuditAnalysisVO vo = auditInsightService.analysis("  ", null, null, null, null, null);

        assertThat(vo.getTrend()).hasSize(7);
        assertThat(vo.getTrend().get(6).getNum()).isEqualTo(6);
        assertThat(vo.getTrend().get(6).getExtra()).isEqualTo(1);
        assertThat(vo.getHourStats()).hasSize(24);
        assertThat(vo.getHourStats().get(10).getNum()).isEqualTo(3);
        assertThat(vo.getHourStats().get(10).getExtra()).isEqualTo(1);
        assertThat(vo.getHourStats().get(0).getNum()).isZero();
        assertThat(vo.getModuleStats()).extracting("percent").containsExactly(100, 50);
        assertThat(vo.getResultStats()).extracting("num").containsExactly(18L, 2L);
        assertThat(vo.getResultStats()).extracting("percent").containsExactly(90, 10);
        assertThat(vo.getRangeLabel()).contains("至");

        ArgumentCaptor<AuditInsightQuery> captor = ArgumentCaptor.forClass(AuditInsightQuery.class);
        verify(auditInsightMapper, times(2)).selectSummary(captor.capture());
        AuditInsightQuery current = captor.getAllValues().get(0);
        assertThat(current.getKeyword()).isNull();
        assertThat(current.getStart()).isEqualTo(LocalDate.now().minusDays(6).atStartOfDay());
    }

    @Test
    @DisplayName("环比取上一等长区间且口径一致")
    void shouldCompareWithPreviousRange() {
        when(auditInsightMapper.selectSummary(any()))
                .thenReturn(summary(20, 18, 2), summary(10, 8, 2));
        when(auditInsightMapper.selectDaily(any())).thenReturn(List.of());
        when(auditInsightMapper.selectHourly(any())).thenReturn(List.of());
        when(auditInsightMapper.selectModuleStats(any(), anyInt())).thenReturn(List.of());
        when(auditInsightMapper.selectOperatorTop(any(), anyInt())).thenReturn(List.of());

        AuditAnalysisVO vo = auditInsightService.analysis(null, null, null, null, "2026-12-08", "2026-12-13");

        assertThat(vo.getPreviousRangeLabel()).isEqualTo("2026-12-02 至 2026-12-07");
        assertThat(vo.getPreviousSummary().getTotal()).isEqualTo(10);
        ArgumentCaptor<AuditInsightQuery> captor = ArgumentCaptor.forClass(AuditInsightQuery.class);
        verify(auditInsightMapper, times(2)).selectSummary(captor.capture());
        AuditInsightQuery previous = captor.getAllValues().get(1);
        assertThat(previous.getStart()).isEqualTo(LocalDate.of(2026, 12, 2).atStartOfDay());
    }

    @Test
    @DisplayName("开始日期晚于结束日期时拒绝查询")
    void shouldRejectInvalidRange() {
        assertThatThrownBy(() -> auditInsightService.analysis(null, null, null, null, "2026-12-10", "2026-12-01"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("开始日期不能晚于结束日期");

        assertThatThrownBy(() -> auditInsightService.analysis(null, null, null, null, "2026/12/01", null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("日期格式应为 yyyy-MM-dd");
    }

    @Test
    @DisplayName("哈希链连续时校验通过")
    void shouldPassIntegrityWhenChainLinked() {
        when(auditInsightMapper.countAll()).thenReturn(2L);
        when(auditInsightMapper.selectHashRows(anyInt())).thenReturn(List.of(
                row(2L, "h1", "h2"),
                row(1L, "GENESIS", "h1")));

        AuditIntegrityVO vo = auditInsightService.integrity();

        assertThat(vo.getStatus()).isEqualTo("PASS");
        assertThat(vo.getChecked()).isEqualTo(2);
        assertThat(vo.getLinkedCount()).isEqualTo(2);
        assertThat(vo.getBrokenCount()).isZero();
        assertThat(vo.isGenesisOk()).isTrue();
        assertThat(vo.isLimited()).isFalse();
    }

    @Test
    @DisplayName("哈希链断裂时标记首个断点并给出断点明细")
    void shouldFlagBrokenChain() {
        when(auditInsightMapper.countAll()).thenReturn(2L);
        when(auditInsightMapper.selectHashRows(anyInt())).thenReturn(List.of(
                row(22L, "tampered", "h22"),
                row(21L, "GENESIS", "h21")));
        when(auditInsightMapper.selectLog(22L)).thenReturn(log(22L, "tampered", "h22"));

        AuditIntegrityVO vo = auditInsightService.integrity();

        assertThat(vo.getStatus()).isEqualTo("FAIL");
        assertThat(vo.getBrokenCount()).isEqualTo(1);
        assertThat(vo.getFirstBrokenId()).isEqualTo(22L);
        assertThat(vo.getFirstBrokenTime()).isNotBlank();
        assertThat(vo.isBreakTruncated()).isFalse();
        assertThat(vo.getBreaks()).hasSize(1);

        AuditChainBreakVO broken = vo.getBreaks().get(0);
        assertThat(broken.getId()).isEqualTo(22L);
        assertThat(broken.getBreakType()).isEqualTo("CHAIN");
        assertThat(broken.getBreakTypeLabel()).isEqualTo("链式断开");
        assertThat(broken.getPrevHash()).isEqualTo("tampered");
        assertThat(broken.getExpectedHash()).isEqualTo("h21");
        assertThat(broken.getHash()).isEqualTo("h22");
        assertThat(broken.getUsername()).isEqualTo("auditadmin");
        assertThat(broken.getModule()).isEqualTo("操作日志");
        assertThat(broken.getAction()).isEqualTo("查询");
        assertThat(broken.getCreateTime()).isNotBlank();
    }

    @Test
    @DisplayName("首条记录缺少创世哈希时断点类型标记为 GENESIS")
    void shouldFlagMissingGenesis() {
        when(auditInsightMapper.countAll()).thenReturn(2L);
        when(auditInsightMapper.selectHashRows(anyInt())).thenReturn(List.of(
                row(2L, "h1", "h2"),
                row(1L, "BAD", "h1")));
        when(auditInsightMapper.selectLog(1L)).thenReturn(log(1L, "BAD", "h1"));

        AuditIntegrityVO vo = auditInsightService.integrity();

        assertThat(vo.getStatus()).isEqualTo("FAIL");
        assertThat(vo.isGenesisOk()).isFalse();
        assertThat(vo.getBreaks()).hasSize(1);
        assertThat(vo.getBreaks().get(0).getBreakType()).isEqualTo("GENESIS");
        assertThat(vo.getBreaks().get(0).getBreakTypeLabel()).isEqualTo("首条缺少创世哈希");
        assertThat(vo.getBreaks().get(0).getExpectedHash()).isEqualTo("GENESIS");
    }

    @Test
    @DisplayName("导出哈希断点清单并写入审计留痕")
    void shouldExportIntegrityBreaks() {
        when(auditInsightMapper.countAll()).thenReturn(2L);
        when(auditInsightMapper.selectHashRows(anyInt())).thenReturn(List.of(
                row(22L, "tampered", "h22"),
                row(21L, "GENESIS", "h21")));
        when(auditInsightMapper.selectLog(22L)).thenReturn(log(22L, "tampered", "h22"));

        AuditExportFile file = auditInsightService.exportIntegrityBreaks();

        String csv = new String(file.getContent(), StandardCharsets.UTF_8);
        assertThat(csv).contains("日志ID,操作时间,操作人,模块,动作,操作对象,结果,断点类型");
        assertThat(csv).contains("链式断开").contains("tampered").contains("h21");
        assertThat(csv).contains("断点条数,1");
        assertThat(file.getRowCount()).isEqualTo(1);
        assertThat(file.getFileName()).contains("审计哈希断点");
        verify(auditService).record(eq("操作日志"), eq("导出哈希断点"), eq("sys_audit_log"), eq("SUCCESS"),
                contains("断点条数：1"));
    }

    @Test
    @DisplayName("仅校验最近 N 条时标注范围且不误判创世块")
    void shouldMarkLimitedRange() {
        when(auditInsightMapper.countAll()).thenReturn(9000L);
        when(auditInsightMapper.selectHashRows(anyInt())).thenReturn(List.of(
                row(9000L, "h8999", "h9000"),
                row(8999L, "h8998", "h8999")));

        AuditIntegrityVO vo = auditInsightService.integrity();

        assertThat(vo.getStatus()).isEqualTo("PASS");
        assertThat(vo.isLimited()).isTrue();
        assertThat(vo.isGenesisOk()).isTrue();
        assertThat(vo.getNote()).contains("最近 2 条").contains("共 9000 条");
    }

    @Test
    @DisplayName("日志详情比对前后记录判断链式关系")
    void shouldTraceDetailChain() {
        when(auditInsightMapper.selectLog(22L)).thenReturn(log(22L, "h1", "h2"));
        when(auditInsightMapper.selectPrev(22L)).thenReturn(row(21L, "GENESIS", "h1"));
        when(auditInsightMapper.selectNext(22L)).thenReturn(row(23L, "h2", "h3"));

        AuditLogDetailVO vo = auditInsightService.detail(22L);

        assertThat(vo.getStatus()).isEqualTo("PASS");
        assertThat(vo.isGenesis()).isFalse();
        assertThat(vo.isPrevMatches()).isTrue();
        assertThat(vo.getNextMatches()).isTrue();
        assertThat(vo.getPrevId()).isEqualTo(21L);
        assertThat(vo.getNextId()).isEqualTo(23L);
        assertThat(vo.getNote()).contains("#21").contains("#23").contains("不复算内容哈希");
    }

    @Test
    @DisplayName("创世块 prev_hash 非 GENESIS 时标记异常")
    void shouldFlagBrokenGenesis() {
        when(auditInsightMapper.selectLog(1L)).thenReturn(log(1L, "x", "h1"));
        when(auditInsightMapper.selectPrev(1L)).thenReturn(null);
        when(auditInsightMapper.selectNext(1L)).thenReturn(null);

        AuditLogDetailVO vo = auditInsightService.detail(1L);

        assertThat(vo.getStatus()).isEqualTo("FAIL");
        assertThat(vo.isGenesis()).isTrue();
        assertThat(vo.isPrevMatches()).isFalse();
        assertThat(vo.getNextMatches()).isNull();
        assertThat(vo.getNote()).contains("链首异常").contains("最后一条");
    }

    @Test
    @DisplayName("日志不存在时拒绝查询")
    void shouldRejectMissingLog() {
        when(auditInsightMapper.selectLog(anyLong())).thenReturn(null);

        assertThatThrownBy(() -> auditInsightService.detail(99L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("日志不存在");
    }

    @Test
    @DisplayName("异常核查聚合失败登录、高频操作、越权被拒与夜间操作")
    void shouldAggregateAnomalies() {
        when(auditInsightMapper.countFailedLogin(any(), any())).thenReturn(7L);
        when(auditInsightMapper.selectFailedLoginTop(any(), any(), anyInt()))
                .thenReturn(List.of(kv("unknown", 4), kv("secadmin", 3)));
        when(auditInsightMapper.selectSummary(any())).thenReturn(summary(20, 18, 2, 4));
        when(auditInsightMapper.selectOperatorTop(any(), anyInt()))
                .thenReturn(List.of(kv("auditadmin", 12), kv("secadmin", 2)));
        when(auditInsightMapper.selectDeniedGrantTop(any(), anyInt())).thenReturn(List.of(kv("secadmin", 2)));
        when(auditInsightMapper.selectNightOperatorTop(any(), anyInt())).thenReturn(List.of(kv("auditadmin", 1)));

        AuditAnomaliesVO vo = auditInsightService.anomalies("2026-12-07", "2026-12-13");

        assertThat(vo.getFailedLoginTotal()).isEqualTo(7);
        assertThat(vo.getFailedLoginTop()).extracting("percent").containsExactly(100, 75);
        assertThat(vo.getFrequentOperators()).extracting("name").containsExactly("auditadmin");
        assertThat(vo.getDeniedGrants()).hasSize(1);
        assertThat(vo.getNightOperators()).hasSize(1);
        assertThat(vo.getRangeLabel()).isEqualTo("2026-12-07 至 2026-12-13");
    }

    @Test
    @DisplayName("阈值命中关注清单按命中优先排序并给出明细动作")
    void shouldBuildAttentionItemsWithHitsFirst() {
        AuditSummaryVO summary = summary(20, 16, 4, 5);
        summary.setNightCount(2);
        summary.setDeniedGrantCount(3);
        summary.setExportCount(5);
        when(auditInsightMapper.selectSummary(any())).thenReturn(summary);
        when(auditInsightMapper.selectDaily(any())).thenReturn(List.of());
        when(auditInsightMapper.selectHourly(any())).thenReturn(List.of());
        when(auditInsightMapper.selectModuleStats(any(), anyInt())).thenReturn(List.of());
        when(auditInsightMapper.selectOperatorTop(any(), anyInt()))
                .thenReturn(List.of(kv("auditadmin", 12), kv("secadmin", 2)));
        when(auditInsightMapper.countFailedLogin(any(), any())).thenReturn(4L);
        when(auditInsightMapper.selectFailedLoginTop(any(), any(), anyInt())).thenReturn(List.of(kv("unknown", 4)));
        when(auditInsightMapper.selectDeniedGrantTop(any(), anyInt())).thenReturn(List.of(kv("secadmin", 3)));
        when(auditInsightMapper.selectNightOperatorTop(any(), anyInt())).thenReturn(List.of(kv("auditadmin", 2)));

        AuditAttentionVO vo = auditInsightService.attention("2026-12-07", "2026-12-13");

        assertThat(vo.getHitCount()).isEqualTo(6);
        assertThat(vo.getItems()).hasSize(6);
        assertThat(vo.getItems().get(0).getKey()).isEqualTo("failRate");
        assertThat(vo.getItems().get(0).isHit()).isTrue();
        assertThat(vo.getItems().get(0).getLevel()).isEqualTo("high");
        assertThat(vo.getItems().get(0).getCondition()).contains("20%");
        assertThat(vo.getItems()).filteredOn(item -> "night".equals(item.getKey()))
                .singleElement()
                .satisfies(item -> {
                    assertThat(item.isHit()).isTrue();
                    assertThat(item.getValue()).isEqualTo(2);
                    assertThat(item.getCondition()).contains("22:00 — 06:00");
                });
        assertThat(vo.getItems()).filteredOn(item -> "frequent".equals(item.getKey()))
                .singleElement()
                .satisfies(item -> assertThat(item.getActionParam()).isEqualTo("auditadmin"));
        assertThat(vo.getItems()).filteredOn(item -> "failedLogin".equals(item.getKey()))
                .singleElement()
                .satisfies(item -> {
                    assertThat(item.getAction()).isEqualTo("LOGIN_CHECK");
                    assertThat(item.getActionParam()).isEqualTo("unknown");
                });
        assertThat(vo.getNote()).contains("命中 6 项");
    }

    @Test
    @DisplayName("阈值全部未命中时关注清单标记为零命中")
    void shouldReportNoAttentionHits() {
        when(auditInsightMapper.selectSummary(any())).thenReturn(summary(0, 0, 0));
        when(auditInsightMapper.selectDaily(any())).thenReturn(List.of());
        when(auditInsightMapper.selectHourly(any())).thenReturn(List.of());
        when(auditInsightMapper.selectModuleStats(any(), anyInt())).thenReturn(List.of());
        when(auditInsightMapper.selectOperatorTop(any(), anyInt())).thenReturn(List.of());
        when(auditInsightMapper.countFailedLogin(any(), any())).thenReturn(0L);
        when(auditInsightMapper.selectFailedLoginTop(any(), any(), anyInt())).thenReturn(List.of());
        when(auditInsightMapper.selectDeniedGrantTop(any(), anyInt())).thenReturn(List.of());
        when(auditInsightMapper.selectNightOperatorTop(any(), anyInt())).thenReturn(List.of());

        AuditAttentionVO vo = auditInsightService.attention(null, null);

        assertThat(vo.getHitCount()).isZero();
        assertThat(vo.getItems()).hasSize(6);
        assertThat(vo.getItems()).allSatisfy(item -> assertThat(item.isHit()).isFalse());
        assertThat(vo.getNote()).contains("命中 0 项");
    }

    @Test
    @DisplayName("导出 CSV 带 BOM、转义字段并写入审计留痕与导出记录")
    void shouldExportCsvWithEscapeAndTrail() {
        SysAuditLog row = log(22L, "h1", "h2");
        row.setUsername("auditadmin");
        row.setModule("操作日志");
        row.setAction("导出");
        row.setDetail("含,逗号\"引号\"");
        when(auditInsightMapper.selectRows(any(), anyInt())).thenReturn(List.of(row));

        AuditExportFile file = auditInsightService.exportCsv(null, null, "auditadmin", "SUCCESS", null, null, null,
                null);

        String csv = new String(file.getContent(), StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\uFEFF");
        assertThat(csv).contains("日志ID,操作时间,操作人,模块,动作,操作对象,结果,IP,详情,上一条哈希,本条哈希");
        assertThat(csv).contains("\"含,逗号\"\"引号\"\"\"");
        assertThat(csv).contains("导出范围,全部");
        assertThat(csv).contains("导出条数,1");
        assertThat(csv).contains("操作人=auditadmin");
        assertThat(file.getRowCount()).isEqualTo(1);
        assertThat(file.getFileName()).contains("审计日志-").endsWith(".csv");
        verify(auditService).record(eq("操作日志"), eq("导出审计日志"), eq("sys_audit_log"), eq("SUCCESS"),
                contains("导出条数：1"));
        verify(auditExportService).record(any(), eq(AuditExportService.SCOPE_ALL), any(), any(), eq(1L),
                eq(file.getFileName()));
    }

    @Test
    @DisplayName("仅失败导出强制结果条件并标记范围")
    void shouldExportFailedScope() {
        SysAuditLog row = log(23L, "h2", "h3");
        row.setResult("FAIL");
        when(auditInsightMapper.selectRows(any(), anyInt())).thenReturn(List.of(row));

        AuditExportFile file = auditInsightService.exportCsv(null, null, null, "SUCCESS", null, null, "fail",
                null);

        assertThat(file.getConditionText()).contains("结果=FAIL");
        assertThat(file.getFileName()).contains("仅失败");
        assertThat(file.getContent()).isNotEmpty();
        ArgumentCaptor<AuditInsightQuery> captor = ArgumentCaptor.forClass(AuditInsightQuery.class);
        verify(auditInsightMapper).selectRows(captor.capture(), anyInt());
        assertThat(captor.getValue().getResult()).isEqualTo("FAIL");
    }

    @Test
    @DisplayName("仅非工作时间导出追加夜间条件并拒绝非法范围")
    void shouldExportNightScopeAndRejectUnknown() {
        when(auditInsightMapper.selectRows(any(), anyInt())).thenReturn(List.of());

        AuditExportFile file = auditInsightService.exportCsv(null, null, null, null, null, null, "night", null);

        assertThat(file.getRowCount()).isZero();
        assertThat(file.getConditionText()).contains("范围=仅非工作时间");
        assertThat(file.getFileName()).contains("仅非工作时间");
        ArgumentCaptor<AuditInsightQuery> captor = ArgumentCaptor.forClass(AuditInsightQuery.class);
        verify(auditInsightMapper).selectRows(captor.capture(), anyInt());
        assertThat(captor.getValue().getNightOnly()).isTrue();

        assertThatThrownBy(() -> auditInsightService.exportCsv(null, null, null, null, null, null, "PAGE", null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("导出范围");
    }

    @Test
    @DisplayName("按发生小时导出时追加时段条件并标注时段")
    void shouldExportWithHourFilter() {
        when(auditInsightMapper.selectRows(any(), anyInt())).thenReturn(List.of());

        AuditExportFile file = auditInsightService.exportCsv(null, null, null, null, null, null, null, 10);

        ArgumentCaptor<AuditInsightQuery> captor = ArgumentCaptor.forClass(AuditInsightQuery.class);
        verify(auditInsightMapper).selectRows(captor.capture(), anyInt());
        assertThat(captor.getValue().getHour()).isEqualTo(10);
        assertThat(file.getConditionText()).contains("时段=10:00");
        assertThatThrownBy(() -> auditInsightService.exportCsv(null, null, null, null, null, null, null, 24))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("时段应为 0—23 时");
    }

    @Test
    @DisplayName("阈值参数缺失时回落默认口径，非法值不生效")
    void shouldFallbackInvalidThresholds() {
        when(sysParamMapper.selectParams(anyList())).thenReturn(List.of(
                param("audit.night.start", "not-a-number"),
                param("audit.night.end", "99")));

        AuditThresholdVO vo = auditInsightService.thresholds();

        assertThat(vo.getNightStart()).isEqualTo(22);
        assertThat(vo.getNightEnd()).isEqualTo(23);
        assertThat(vo.getFrequentFactor()).isEqualTo(2);
        assertThat(vo.getFrequentMin()).isEqualTo(3);
        assertThat(vo.getFailRate()).isEqualTo(20);
        assertThat(vo.getNote()).contains("22:00").contains("23:00");
    }

    @Test
    @DisplayName("阈值参数可配置并作用于夜间统计与高频判定")
    void shouldApplyConfiguredThresholds() {
        when(sysParamMapper.selectParams(anyList())).thenReturn(List.of(
                param("audit.night.start", "21"), param("audit.night.end", "7"),
                param("audit.frequent.factor", "3"), param("audit.frequent.min", "5"),
                param("audit.fail.rate", "15")));
        when(auditInsightMapper.countFailedLogin(any(), any())).thenReturn(0L);
        when(auditInsightMapper.selectFailedLoginTop(any(), any(), anyInt())).thenReturn(List.of());
        when(auditInsightMapper.selectSummary(any())).thenReturn(summary(20, 18, 2, 4));
        when(auditInsightMapper.selectOperatorTop(any(), anyInt()))
                .thenReturn(List.of(kv("auditadmin", 16), kv("secadmin", 6)));
        when(auditInsightMapper.selectDeniedGrantTop(any(), anyInt())).thenReturn(List.of());
        when(auditInsightMapper.selectNightOperatorTop(any(), anyInt())).thenReturn(List.of());

        AuditAnomaliesVO anomalies = auditInsightService.anomalies("2026-12-07", "2026-12-13");

        assertThat(anomalies.getThresholds().getNightStart()).isEqualTo(21);
        assertThat(anomalies.getThresholds().getFailRate()).isEqualTo(15);
        assertThat(anomalies.getFrequentOperators()).extracting("name").containsExactly("auditadmin");
        assertThat(anomalies.getNote()).contains("21:00").contains("07:00").contains("3 倍");
    }

    @Test
    @DisplayName("登录核查聚合登录结果、在线会话与来源 IP")
    void shouldCheckLoginAndSessions() {
        when(auditInsightMapper.countLogin(any(), any(), eq("auditadmin"))).thenReturn(12L);
        when(auditInsightMapper.countLoginFailed(any(), any(), eq("auditadmin"))).thenReturn(3L);
        when(auditInsightMapper.countActiveSessions("auditadmin")).thenReturn(2L);
        when(auditInsightMapper.selectActiveSessionIps(eq("auditadmin"), anyInt()))
                .thenReturn(List.of(sessionIp("10.0.0.8", 2)));
        when(auditInsightMapper.selectLoginEvents(any(), any(), eq("auditadmin"), anyInt()))
                .thenReturn(List.of(loginLog(31L, 1, LocalDateTime.now())));

        AuditLoginCheckVO vo = auditInsightService.loginCheck(" auditadmin ", "2026-12-07", "2026-12-13");

        assertThat(vo.getUsername()).isEqualTo("auditadmin");
        assertThat(vo.getTotal()).isEqualTo(12);
        assertThat(vo.getFailed()).isEqualTo(3);
        assertThat(vo.getSuccess()).isEqualTo(9);
        assertThat(vo.getActiveSessionCount()).isEqualTo(2);
        assertThat(vo.getSessionIps()).extracting("ip").containsExactly("10.0.0.8");
        assertThat(vo.getEvents()).hasSize(1);
        assertThat(vo.getNote()).contains("25%");
        assertThat(vo.getRangeLabel()).isEqualTo("2026-12-07 至 2026-12-13");
    }

    @Test
    @DisplayName("登录核查与时间线必须指定账号")
    void shouldRejectMissingUsername() {
        assertThatThrownBy(() -> auditInsightService.loginCheck("  ", null, null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("账号不能为空");
        assertThatThrownBy(() -> auditInsightService.timeline(null, null, null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("账号不能为空");
    }

    @Test
    @DisplayName("行为时间线合并操作与登录事件并按时间倒序")
    void shouldMergeTimelineEvents() {
        SysAuditLog operation = log(21L, "h1", "h2");
        operation.setCreateTime(LocalDateTime.of(2026, 12, 13, 10, 0));
        operation.setModule("用户管理");
        operation.setAction("新增用户");
        when(auditInsightMapper.selectUserRows(eq("auditadmin"), any(), any(), anyInt()))
                .thenReturn(List.of(operation));
        when(auditInsightMapper.selectLoginEvents(any(), any(), eq("auditadmin"), anyInt()))
                .thenReturn(List.of(loginLog(31L, 0, LocalDateTime.of(2026, 12, 13, 11, 0))));

        AuditTimelineVO vo = auditInsightService.timeline("auditadmin", "2026-12-07", "2026-12-13");

        assertThat(vo.getUsername()).isEqualTo("auditadmin");
        assertThat(vo.getEvents()).hasSize(2);
        assertThat(vo.getEvents().get(0).getType()).isEqualTo("登录");
        assertThat(vo.getEvents().get(0).getResult()).isEqualTo("FAIL");
        assertThat(vo.getEvents().get(0).getDetail()).contains("失败原因");
        assertThat(vo.getEvents().get(1).getType()).isEqualTo("操作");
        assertThat(vo.getEvents().get(1).getModule()).isEqualTo("用户管理");
        assertThat(vo.getNote()).contains("精确匹配");
    }

    @Test
    @DisplayName("审计对象追踪按模块与对象聚合操作规模并默认近 7 日")
    void shouldListAuditObjects() {
        when(auditInsightMapper.selectObjectRows(isNull(), any(), any(), anyInt()))
                .thenReturn(List.of(objectRow("用户管理", "sys_user#5", 6, 2, 1)));

        AuditObjectListVO vo = auditInsightService.objects(null, null, null);

        assertThat(vo.getRangeLabel()).isEqualTo(LocalDate.now().minusDays(6) + " 至 " + LocalDate.now());
        assertThat(vo.getObjects()).hasSize(1);
        assertThat(vo.getObjects().get(0).getTarget()).isEqualTo("sys_user#5");
        assertThat(vo.getObjects().get(0).getOperatorCount()).isEqualTo(2);
        assertThat(vo.getNote()).contains("TOP 12").contains("点击对象");
    }

    @Test
    @DisplayName("对象全生命周期关联用户实体登录事件并按时间倒序合并")
    void shouldTraceUserObjectWithLoginEvents() {
        when(auditInsightMapper.selectObjectSummary(eq("用户管理"), eq("sys_user#5"), any(), any()))
                .thenReturn(objectRow("用户管理", "sys_user#5", 3, 2, 1));
        SysAuditLog operation = log(41L, "h1", "h2");
        operation.setModule("用户管理");
        operation.setAction("锁定账号");
        operation.setTarget("sys_user#5");
        operation.setCreateTime(LocalDateTime.of(2026, 12, 13, 9, 0));
        when(auditInsightMapper.selectObjectEvents(eq("用户管理"), eq("sys_user#5"), any(), any(), anyInt()))
                .thenReturn(List.of(operation));
        when(auditInsightMapper.selectUsernameById(5L)).thenReturn("auditadmin");
        when(auditInsightMapper.selectLoginEvents(any(), any(), eq("auditadmin"), anyInt()))
                .thenReturn(List.of(loginLog(51L, 0, LocalDateTime.of(2026, 12, 13, 10, 0))));

        AuditObjectDetailVO vo = auditInsightService.objectDetail(" 用户管理 ", " sys_user#5 ",
                "2026-12-07", "2026-12-13");

        assertThat(vo.getModule()).isEqualTo("用户管理");
        assertThat(vo.getTarget()).isEqualTo("sys_user#5");
        assertThat(vo.getTotal()).isEqualTo(3);
        assertThat(vo.getFailCount()).isEqualTo(1);
        assertThat(vo.getSuccessCount()).isEqualTo(2);
        assertThat(vo.getOperatorCount()).isEqualTo(2);
        assertThat(vo.getAccount()).isEqualTo("auditadmin");
        assertThat(vo.getFirstTime()).isNotNull();
        assertThat(vo.getEvents()).hasSize(2);
        assertThat(vo.getEvents().get(0).getType()).isEqualTo("登录");
        assertThat(vo.getEvents().get(0).getResult()).isEqualTo("FAIL");
        assertThat(vo.getEvents().get(1).getType()).isEqualTo("操作");
        assertThat(vo.getNote()).contains("auditadmin");
    }

    @Test
    @DisplayName("对象追踪缺少对象或日期倒置时拒绝查询")
    void shouldRejectInvalidObjectQuery() {
        assertThatThrownBy(() -> auditInsightService.objectDetail("用户管理", "  ", null, null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("操作对象不能为空");
        assertThatThrownBy(() -> auditInsightService.objects(null, "2026-12-13", "2026-12-07"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("开始日期不能晚于结束日期");
    }

    @Test
    @DisplayName("区间对比按模块与操作人输出新增与减少 TOP")
    void shouldCompareWithPreviousEqualRange() {
        when(auditInsightMapper.selectModuleStats(any(), anyInt()))
                .thenReturn(List.of(kv("用户管理", 12), kv("用户授权", 4)),
                        List.of(kv("用户管理", 6), kv("角色管理", 3)));
        when(auditInsightMapper.selectOperatorTop(any(), anyInt()))
                .thenReturn(List.of(kv("auditadmin", 10)), List.of(kv("auditadmin", 10)));

        AuditCompareVO vo = auditInsightService.compare(null, null, null, null, "2026-12-08", "2026-12-13");

        assertThat(vo.getRangeLabel()).isEqualTo("2026-12-08 至 2026-12-13");
        assertThat(vo.getPreviousRangeLabel()).isEqualTo("2026-12-02 至 2026-12-07");
        assertThat(vo.getNote()).contains("等长前移");

        AuditCompareSectionVO modules = vo.getModules();
        assertThat(modules.getLabel()).isEqualTo("模块");
        assertThat(modules.getNewCount()).isEqualTo(1L);
        assertThat(modules.getChangedCount()).isEqualTo(3L);
        assertThat(modules.getIncreases()).extracting("name").containsExactly("用户管理", "用户授权");
        assertThat(modules.getIncreases().get(0).getDelta()).isEqualTo(6);
        assertThat(modules.getIncreases().get(0).getDeltaPercent()).isEqualTo(100);
        assertThat(modules.getIncreases().get(0).getTrend()).isEqualTo("UP");
        assertThat(modules.getIncreases().get(1).getTrend()).isEqualTo("NEW");
        assertThat(modules.getIncreases().get(1).getDeltaPercent()).isNull();
        assertThat(modules.getDecreases()).extracting("name").containsExactly("角色管理");
        assertThat(modules.getDecreases().get(0).getDelta()).isEqualTo(-3);
        assertThat(modules.getDecreases().get(0).getDeltaPercent()).isEqualTo(-100);

        AuditCompareSectionVO operators = vo.getOperators();
        assertThat(operators.getLabel()).isEqualTo("操作人");
        assertThat(operators.getIncreases()).isEmpty();
        assertThat(operators.getDecreases()).isEmpty();
        assertThat(operators.getChangedCount()).isZero();
    }

    @Test
    @DisplayName("区间对比日期倒置时拒绝查询")
    void shouldRejectInvalidCompareRange() {
        assertThatThrownBy(() -> auditInsightService.compare(null, null, null, null, "2026-12-13", "2026-12-07"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("开始日期不能晚于结束日期");
    }

    @Test
    @DisplayName("归档报告对比输出快照差与按归档口径统计的分布差异")
    void shouldCompareArchivedReports() {
        SysAuditReport left = archive(1L, 100, 10);
        SysAuditReport right = archive(2L, 120, 24);
        when(auditReportArchiveService.load(1L)).thenReturn(left);
        when(auditReportArchiveService.load(2L)).thenReturn(right);
        when(auditReportArchiveService.toVO(any())).thenAnswer(invocation -> {
            AuditReportArchiveVO vo = new AuditReportArchiveVO();
            vo.setId(((SysAuditReport) invocation.getArgument(0)).getId());
            return vo;
        });
        when(auditInsightMapper.selectModuleStats(any(), anyInt()))
                .thenReturn(List.of(kv("用户管理", 12)), List.of(kv("用户管理", 6), kv("角色管理", 3)));
        when(auditInsightMapper.selectOperatorTop(any(), anyInt()))
                .thenReturn(List.of(kv("auditadmin", 10)), List.of(kv("auditadmin", 10)));

        AuditReportCompareVO vo = auditInsightService.compareArchives(1L, 2L);

        assertThat(vo.getLeft().getId()).isEqualTo(1L);
        assertThat(vo.getRight().getId()).isEqualTo(2L);
        assertThat(vo.getTotalDelta()).isEqualTo(20);
        assertThat(vo.getFailDelta()).isEqualTo(14);
        assertThat(vo.getLeftFailRate()).isEqualTo(10.0);
        assertThat(vo.getRightFailRate()).isEqualTo(20.0);
        assertThat(vo.getFailRateDelta()).isEqualTo(10.0);
        assertThat(vo.getModules().getIncreases()).extracting("name").containsExactly("用户管理");
        assertThat(vo.getModules().getDecreases()).extracting("name").containsExactly("角色管理");
        assertThat(vo.getOperators().getChangedCount()).isZero();
        assertThat(vo.getNote()).contains("对照（右）");
        verify(auditService, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("归档对比拒绝同一份报告或缺少归档")
    void shouldRejectInvalidArchiveCompare() {
        assertThatThrownBy(() -> auditInsightService.compareArchives(1L, 1L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("同一份");
        assertThatThrownBy(() -> auditInsightService.compareArchives(null, 2L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请选择两份");
        when(auditReportArchiveService.load(9L)).thenThrow(new BizException("报告不存在或已删除"));
        assertThatThrownBy(() -> auditInsightService.compareArchives(9L, 2L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("报告不存在");
    }

    private SysAuditReport archive(Long id, long total, long fail) {
        SysAuditReport entity = new SysAuditReport();
        entity.setId(id);
        entity.setTitle("审计摘要报告");
        entity.setRangeLabel("2026-12-07 至 2026-12-13");
        entity.setStartDate(LocalDate.of(2026, 12, 7));
        entity.setEndDate(LocalDate.of(2026, 12, 13));
        entity.setTotalCount(total);
        entity.setFailCount(fail);
        return entity;
    }

    @Test
    @DisplayName("对象风险画像按四维加权计算风险分并给出处置建议")
    void shouldProfileObjectRiskWithScoreAndAdvice() {
        when(auditInsightMapper.selectObjectRiskRows(isNull(), any(), any(), anyInt(), anyInt(), anyInt()))
                .thenReturn(List.of(
                        riskRow("用户管理", "sys_user#5", 10, 2, 4, 3, 0),
                        riskRow("用户授权", "sys_role#2", 10, 3, 0, 0, 2)));
        when(auditInsightMapper.selectUsernameById(5L)).thenReturn("secadmin");

        AuditObjectRiskListVO vo = auditInsightService.objectRisk(null, "2026-12-07", "2026-12-13", null);

        assertThat(vo.getRangeLabel()).isEqualTo("2026-12-07 至 2026-12-13");
        assertThat(vo.getCandidateCount()).isEqualTo(2);
        assertThat(vo.getHighCount()).isEqualTo(1);
        assertThat(vo.getMediumCount()).isEqualTo(1);
        assertThat(vo.getObjects()).hasSize(2);
        assertThat(vo.getNote()).contains("风险分").contains("越权关联");

        AuditObjectRiskVO first = vo.getObjects().get(0);
        assertThat(first.getTarget()).isEqualTo("sys_user#5");
        assertThat(first.getFailRate()).isEqualTo(40);
        assertThat(first.getNightRate()).isEqualTo(30);
        assertThat(first.getNumRatio()).isEqualTo(1.0);
        assertThat(first.getRiskScore()).isEqualTo(62);
        assertThat(first.getRiskLevel()).isEqualTo("high");
        assertThat(first.getAccount()).isEqualTo("secadmin");
        assertThat(first.getReasons()).contains("失败率 40%（预警线 20%）").contains("夜间操作 3 次，占比 30%");
        assertThat(first.getAdvice()).contains("优先核查");

        AuditObjectRiskVO second = vo.getObjects().get(1);
        assertThat(second.getTarget()).isEqualTo("sys_role#2");
        assertThat(second.getDeniedCount()).isEqualTo(2);
        assertThat(second.getRiskScore()).isEqualTo(30);
        assertThat(second.getRiskLevel()).isEqualTo("medium");
        assertThat(second.getAccount()).isNull();
        assertThat(second.getReasons()).contains("越权授予被拒 2 次");
    }

    @Test
    @DisplayName("对象风险画像无候选对象时返回空榜并给出零值")
    void shouldReturnEmptyObjectRisk() {
        when(auditInsightMapper.selectObjectRiskRows(isNull(), any(), any(), anyInt(), anyInt(), anyInt()))
                .thenReturn(List.of());

        AuditObjectRiskListVO vo = auditInsightService.objectRisk(null, null, null, null);

        assertThat(vo.getRangeLabel()).isEqualTo(LocalDate.now().minusDays(6) + " 至 " + LocalDate.now());
        assertThat(vo.getCandidateCount()).isZero();
        assertThat(vo.getHighCount()).isZero();
        assertThat(vo.getMediumCount()).isZero();
        assertThat(vo.getObjects()).isEmpty();
        assertThat(vo.getNote()).contains("候选池");
    }

    @Test
    @DisplayName("对象风险画像日期倒置时拒绝查询")
    void shouldRejectInvalidObjectRiskRange() {
        assertThatThrownBy(() -> auditInsightService.objectRisk(null, "2026-12-13", "2026-12-07", null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("开始日期不能晚于结束日期");
    }

    @Test
    @DisplayName("对象风险画像回显处置状态并支持按处置状态筛选")
    void shouldAnnotateAndFilterDisposal() {
        when(auditInsightMapper.selectObjectRiskRows(isNull(), any(), any(), anyInt(), anyInt(), anyInt()))
                .thenReturn(List.of(
                        riskRow("用户管理", "sys_user#5", 10, 2, 4, 3, 0),
                        riskRow("用户授权", "sys_role#2", 10, 3, 0, 0, 2)));
        SysAuditDisposal handled = new SysAuditDisposal();
        handled.setId(21L);
        handled.setModule("用户授权");
        handled.setTarget("sys_role#2");
        handled.setStatus("CONFIRMED");
        handled.setHandler("auditadmin");
        handled.setRemark("已核对授权记录");
        handled.setHandleTime(LocalDateTime.of(2026, 12, 13, 18, 0));
        when(auditDisposalMapper.selectList(any())).thenReturn(List.of(handled));

        AuditObjectRiskListVO all = auditInsightService.objectRisk(null, "2026-12-07", "2026-12-13", null);
        assertThat(all.getObjects()).hasSize(2);
        AuditObjectRiskVO pending = all.getObjects().stream()
                .filter(row -> "sys_user#5".equals(row.getTarget())).findFirst().orElseThrow();
        assertThat(pending.getDisposalStatus()).isNull();
        assertThat(pending.getDisposalStatusLabel()).isEqualTo("未处置");
        AuditObjectRiskVO handledRow = all.getObjects().stream()
                .filter(row -> "sys_role#2".equals(row.getTarget())).findFirst().orElseThrow();
        assertThat(handledRow.getDisposalId()).isEqualTo(21L);
        assertThat(handledRow.getDisposalStatusLabel()).isEqualTo("已核查");
        assertThat(handledRow.getDisposalRemark()).isEqualTo("已核对授权记录");
        assertThat(handledRow.getDisposalHandler()).isEqualTo("auditadmin");

        AuditObjectRiskListVO none = auditInsightService.objectRisk(null, "2026-12-07", "2026-12-13", "NONE");
        assertThat(none.getCandidateCount()).isEqualTo(1);
        assertThat(none.getObjects()).hasSize(1);
        assertThat(none.getObjects().get(0).getTarget()).isEqualTo("sys_user#5");

        AuditObjectRiskListVO confirmed = auditInsightService.objectRisk(null, "2026-12-07", "2026-12-13",
                " confirmed ");
        assertThat(confirmed.getObjects()).hasSize(1);
        assertThat(confirmed.getObjects().get(0).getTarget()).isEqualTo("sys_role#2");
    }

    @Test
    @DisplayName("对象风险画像拒绝未知处置状态筛选")
    void shouldRejectInvalidDisposalFilter() {
        assertThatThrownBy(() -> auditInsightService.objectRisk(null, null, null, "DONE"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("处置状态仅支持未处置");
    }

    @Test
    @DisplayName("操作人行为基线按区间整体基线计算偏离分与命中原因")
    void shouldProfileOperatorBaseline() {
        AuditSummaryVO summary = new AuditSummaryVO();
        summary.setTotal(30);
        summary.setSuccessCount(22);
        summary.setFailCount(8);
        summary.setOperatorCount(2);
        summary.setNightCount(6);
        when(auditInsightMapper.selectOperatorProfileRows(any(), anyInt(), anyInt(), anyInt()))
                .thenReturn(List.of(
                        profileRow("auditadmin", 20, 8, 6, 2, 2),
                        profileRow("viewer", 10, 0, 0, 0, 1)));
        when(auditInsightMapper.selectSummary(any())).thenReturn(summary);
        when(auditInsightMapper.selectOperatorHourRows(any(), anyList()))
                .thenReturn(List.of(hourRow("auditadmin", 10, 5), hourRow("auditadmin", 22, 3),
                        hourRow("viewer", 9, 10)));
        when(auditInsightMapper.selectOperatorModuleRows(any(), anyList()))
                .thenReturn(List.of(moduleRow("auditadmin", "用户管理", 12),
                        moduleRow("auditadmin", "用户授权", 8), moduleRow("viewer", "用户管理", 10)));

        AuditOperatorBaselineListVO vo = auditInsightService.operatorBaseline(
                null, null, null, null, "2026-12-07", "2026-12-13");

        assertThat(vo.getRangeLabel()).isEqualTo("2026-12-07 至 2026-12-13");
        assertThat(vo.getCandidateCount()).isEqualTo(2);
        assertThat(vo.getHighCount()).isEqualTo(1);
        assertThat(vo.getMediumCount()).isZero();
        assertThat(vo.getBaseline().getTotal()).isEqualTo(30);
        assertThat(vo.getBaseline().getFailRate()).isEqualTo(27);
        assertThat(vo.getBaseline().getNightRate()).isEqualTo(20);
        assertThat(vo.getBaseline().getAvgOps()).isEqualTo(15.0);
        assertThat(vo.getNote()).contains("基线").contains("偏离分");

        AuditOperatorBaselineVO first = vo.getOperators().get(0);
        assertThat(first.getUsername()).isEqualTo("auditadmin");
        assertThat(first.getFailRate()).isEqualTo(40);
        assertThat(first.getNightRate()).isEqualTo(30);
        assertThat(first.getOpsShare()).isEqualTo(67);
        assertThat(first.getOpsRatio()).isEqualTo(1.3);
        assertThat(first.getTopModule()).isEqualTo("用户管理");
        assertThat(first.getTopModuleShare()).isEqualTo(60);
        assertThat(first.getTopHours()).containsExactly("10:00", "22:00");
        assertThat(first.getDeviationScore()).isEqualTo(78);
        assertThat(first.getDeviationLevel()).isEqualTo("high");
        assertThat(first.getReasons()).contains("失败率 40%（基线 27%，预警线 20%）")
                .contains("越权授予被拒 2 次");
        assertThat(first.getAdvice()).contains("优先核查");

        AuditOperatorBaselineVO second = vo.getOperators().get(1);
        assertThat(second.getUsername()).isEqualTo("viewer");
        assertThat(second.getDeviationScore()).isEqualTo(7);
        assertThat(second.getDeviationLevel()).isEqualTo("low");
        assertThat(second.getTopHours()).containsExactly("09:00");
        assertThat(second.getReasons()).containsExactly("区间内未偏离整体基线");
    }

    @Test
    @DisplayName("操作人行为基线无数据时返回零值基线")
    void shouldReturnEmptyOperatorBaseline() {
        when(auditInsightMapper.selectOperatorProfileRows(any(), anyInt(), anyInt(), anyInt()))
                .thenReturn(List.of());
        when(auditInsightMapper.selectSummary(any())).thenReturn(summary(0, 0, 0, 0));

        AuditOperatorBaselineListVO vo = auditInsightService.operatorBaseline(
                null, null, null, null, null, null);

        assertThat(vo.getCandidateCount()).isZero();
        assertThat(vo.getHighCount()).isZero();
        assertThat(vo.getMediumCount()).isZero();
        assertThat(vo.getOperators()).isEmpty();
        assertThat(vo.getBaseline().getTotal()).isZero();
        assertThat(vo.getBaseline().getFailRate()).isZero();
        assertThat(vo.getBaseline().getAvgOps()).isZero();
    }

    @Test
    @DisplayName("操作人行为基线日期倒置时拒绝查询")
    void shouldRejectInvalidOperatorBaselineRange() {
        assertThatThrownBy(() -> auditInsightService.operatorBaseline(
                null, null, null, null, "2026-12-13", "2026-12-07"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("开始日期不能晚于结束日期");
    }

    @Test
    @DisplayName("审计摘要报告生成自包含 HTML 并转义动态字段")
    void shouldGenerateEscapedReport() {
        when(auditInsightMapper.selectSummary(any()))
                .thenReturn(summary(20, 18, 2, 4), summary(10, 8, 2, 3));
        when(auditInsightMapper.selectDaily(any())).thenReturn(List.of());
        when(auditInsightMapper.selectHourly(any())).thenReturn(List.of());
        when(auditInsightMapper.selectModuleStats(any(), anyInt()))
                .thenReturn(List.of(kv("<script>alert(1)</script>", 10)));
        when(auditInsightMapper.selectOperatorTop(any(), anyInt())).thenReturn(List.of(kv("auditadmin", 12)));
        when(auditInsightMapper.countFailedLogin(any(), any())).thenReturn(3L);
        when(auditInsightMapper.selectFailedLoginTop(any(), any(), anyInt())).thenReturn(List.of(kv("unknown", 3)));
        when(auditInsightMapper.selectDeniedGrantTop(any(), anyInt())).thenReturn(List.of());
        when(auditInsightMapper.selectNightOperatorTop(any(), anyInt())).thenReturn(List.of());
        when(auditReportArchiveService.record(isNull(), isNull(), isNull(), isNull(),
                any(), any(), any(AuditAnalysisVO.class), any())).thenReturn(88L);

        AuditReportVO vo = auditInsightService.report(null, null, null, null, "2026-12-07", "2026-12-13");

        assertThat(vo.getTitle()).isEqualTo("审计摘要报告");
        assertThat(vo.getArchiveId()).isEqualTo(88L);
        assertThat(vo.getRangeLabel()).isEqualTo("2026-12-07 至 2026-12-13");
        assertThat(vo.getGeneratedAt()).isNotBlank();
        assertThat(vo.getHtml()).contains("审计摘要报告").contains("24 小时分布").contains("阈值口径");
        assertThat(vo.getHtml()).contains("&lt;script&gt;alert(1)&lt;/script&gt;");
        assertThat(vo.getHtml()).doesNotContain("<script>alert(1)</script>");
        verify(auditService).record(eq("操作日志"), eq("生成审计摘要"), eq("sys_audit_log"), eq("SUCCESS"),
                contains("2026-12-07 至 2026-12-13"));
        verify(auditReportArchiveService).record(isNull(), isNull(), isNull(), isNull(),
                eq(LocalDate.of(2026, 12, 7)), eq(LocalDate.of(2026, 12, 13)),
                any(AuditAnalysisVO.class), any());
    }

    private AuditOperatorProfileRowVO profileRow(String username, long num, long fail, long night,
                                                 long denied, long modules) {
        AuditOperatorProfileRowVO vo = new AuditOperatorProfileRowVO();
        vo.setUsername(username);
        vo.setNum(num);
        vo.setFailCount(fail);
        vo.setNightCount(night);
        vo.setDeniedCount(denied);
        vo.setModuleCount(modules);
        vo.setFirstTime(LocalDateTime.of(2026, 12, 7, 8, 0));
        vo.setLastTime(LocalDateTime.of(2026, 12, 13, 10, 0));
        return vo;
    }

    private AuditOperatorHourRowVO hourRow(String username, int hour, long num) {
        AuditOperatorHourRowVO vo = new AuditOperatorHourRowVO();
        vo.setUsername(username);
        vo.setHour(hour);
        vo.setNum(num);
        return vo;
    }

    private AuditOperatorModuleRowVO moduleRow(String username, String module, long num) {
        AuditOperatorModuleRowVO vo = new AuditOperatorModuleRowVO();
        vo.setUsername(username);
        vo.setModule(module);
        vo.setNum(num);
        return vo;
    }

    private AuditObjectRiskVO riskRow(String module, String target, long num, long operators,
                                      long fail, long night, long denied) {
        AuditObjectRiskVO vo = new AuditObjectRiskVO();
        vo.setModule(module);
        vo.setTarget(target);
        vo.setNum(num);
        vo.setOperatorCount(operators);
        vo.setFailCount(fail);
        vo.setNightCount(night);
        vo.setDeniedCount(denied);
        vo.setFirstTime(LocalDateTime.of(2026, 12, 11, 8, 0));
        vo.setLastTime(LocalDateTime.of(2026, 12, 13, 10, 0));
        return vo;
    }

    private AuditObjectRowVO objectRow(String module, String target, long num, long operators, long fail) {
        AuditObjectRowVO vo = new AuditObjectRowVO();
        vo.setModule(module);
        vo.setTarget(target);
        vo.setNum(num);
        vo.setOperatorCount(operators);
        vo.setFailCount(fail);
        vo.setFirstTime(LocalDateTime.of(2026, 12, 11, 8, 0));
        vo.setLastTime(LocalDateTime.of(2026, 12, 13, 10, 0));
        return vo;
    }

    private AuditSummaryVO summary(long total, long success, long fail) {
        return summary(total, success, fail, 0);
    }

    private AuditSummaryVO summary(long total, long success, long fail, long operators) {
        AuditSummaryVO vo = new AuditSummaryVO();
        vo.setTotal(total);
        vo.setSuccessCount(success);
        vo.setFailCount(fail);
        vo.setOperatorCount(operators);
        return vo;
    }

    private WorkbenchDayCountVO dayCount(LocalDate day, long num, long extra) {
        WorkbenchDayCountVO vo = new WorkbenchDayCountVO();
        vo.setDay(day);
        vo.setNum(num);
        vo.setExtra(extra);
        return vo;
    }

    private AuditHourRowVO hourCount(int hour, long num, long extra) {
        AuditHourRowVO vo = new AuditHourRowVO();
        vo.setHour(hour);
        vo.setNum(num);
        vo.setExtra(extra);
        return vo;
    }

    private SysParam param(String key, String value) {
        SysParam vo = new SysParam();
        vo.setParamKey(key);
        vo.setParamValue(value);
        return vo;
    }

    private AuditSessionIpVO sessionIp(String ip, long num) {
        AuditSessionIpVO vo = new AuditSessionIpVO();
        vo.setIp(ip);
        vo.setNum(num);
        vo.setLastActiveTime(LocalDateTime.now());
        return vo;
    }

    private SysLoginLog loginLog(Long id, int success, LocalDateTime time) {
        SysLoginLog vo = new SysLoginLog();
        vo.setId(id);
        vo.setUsername("auditadmin");
        vo.setIp("10.0.0.9");
        vo.setClient("Chrome / macOS");
        vo.setSuccess(success);
        vo.setFailReason(success == 1 ? null : "口令错误");
        vo.setCreateTime(time);
        return vo;
    }

    private WorkbenchKVVO kv(String name, long num) {
        WorkbenchKVVO vo = new WorkbenchKVVO();
        vo.setName(name);
        vo.setNum(num);
        return vo;
    }

    private AuditHashRowVO row(Long id, String prevHash, String hash) {
        AuditHashRowVO vo = new AuditHashRowVO();
        vo.setId(id);
        vo.setPrevHash(prevHash);
        vo.setHash(hash);
        vo.setCreateTime(LocalDateTime.now());
        return vo;
    }

    private SysAuditLog log(Long id, String prevHash, String hash) {
        SysAuditLog vo = new SysAuditLog();
        vo.setId(id);
        vo.setUsername("auditadmin");
        vo.setModule("操作日志");
        vo.setAction("查询");
        vo.setResult("SUCCESS");
        vo.setPrevHash(prevHash);
        vo.setHash(hash);
        vo.setCreateTime(LocalDateTime.now());
        return vo;
    }
}
