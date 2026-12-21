package cn.com.css.system.service;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.dto.AuditAnalysisVO;
import cn.com.css.system.dto.AuditDisposalSaveRequest;
import cn.com.css.system.dto.AuditDisposalVO;
import cn.com.css.system.dto.AuditRuleEvalVO;
import cn.com.css.system.dto.AuditRuleSaveRequest;
import cn.com.css.system.dto.AuditRuleVO;
import cn.com.css.system.dto.AuditSummaryVO;
import cn.com.css.system.entity.SysAuditRule;
import cn.com.css.system.mapper.AuditRuleMapper;
import cn.com.css.system.service.impl.AuditRuleServiceImpl;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@ExtendWith(MockitoExtension.class)
@DisplayName("自定义异常规则：保存校验、评估命中与删除")
class AuditRuleServiceTest {

    @Mock
    private AuditRuleMapper auditRuleMapper;

    @Mock
    private AuditInsightService auditInsightService;

    @Mock
    private AuditDisposalService auditDisposalService;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private AuditRuleServiceImpl service;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("新增规则规范指标与比较符并写入审计留痕")
    void shouldCreateRule() {
        login();
        when(auditRuleMapper.insert(any(SysAuditRule.class))).thenAnswer(invocation -> {
            SysAuditRule entity = invocation.getArgument(0);
            entity.setId(9L);
            return 1;
        });

        AuditRuleVO vo = service.save(request(null, "失败率 偏高", "fail_rate", "gte", "20", null));

        assertThat(vo.getId()).isEqualTo(9L);
        assertThat(vo.getMetric()).isEqualTo("FAIL_RATE");
        assertThat(vo.getComparator()).isEqualTo("GTE");
        assertThat(vo.getConditionText()).isEqualTo("失败率(%) ≥ 20");
        assertThat(vo.isEnabled()).isTrue();
        assertThat(vo.getCreatedBy()).isEqualTo("auditadmin");

        ArgumentCaptor<SysAuditRule> captor = ArgumentCaptor.forClass(SysAuditRule.class);
        verify(auditRuleMapper).insert(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("失败率 偏高");
        verify(auditService).record(eq("审计工作台"), eq("新增异常规则"),
                eq("sys_audit_rule"), eq("SUCCESS"), contains("失败率(%) ≥ 20"));
    }

    @Test
    @DisplayName("指标不受支持或规则不存在时拒绝保存")
    void shouldRejectInvalidRule() {
        assertThatThrownBy(() -> service.save(request(null, "未知指标", "UNKNOWN", "GTE", "10", null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("指标不受支持");

        when(auditRuleMapper.selectById(88L)).thenReturn(null);
        assertThatThrownBy(() -> service.save(request(88L, "更新", "TOTAL", "GTE", "10", true)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("规则不存在");
        verify(auditRuleMapper, never()).updateById(any(SysAuditRule.class));
    }

    @Test
    @DisplayName("按区间指标逐条评估并统计命中数")
    void shouldEvaluateRules() {
        when(auditRuleMapper.selectList(any())).thenReturn(List.of(
                rule(1L, "失败率偏高", "FAIL_RATE", "GTE", "20"),
                rule(2L, "总量过大", "TOTAL", "GTE", "1000")));
        AuditSummaryVO summary = new AuditSummaryVO();
        summary.setTotal(200);
        summary.setFailCount(51);
        summary.setNightCount(3);
        summary.setOperatorCount(4);
        summary.setModuleCount(5);
        AuditAnalysisVO analysis = new AuditAnalysisVO();
        analysis.setSummary(summary);
        analysis.setRangeLabel("2026-12-07 至 2026-12-13");
        when(auditInsightService.analysis(null, null, null, null, "2026-12-07", "2026-12-13"))
                .thenReturn(analysis);

        AuditRuleEvalVO vo = service.evaluate("2026-12-07", "2026-12-13");

        assertThat(vo.getRangeLabel()).isEqualTo("2026-12-07 至 2026-12-13");
        assertThat(vo.getEvaluatedCount()).isEqualTo(2);
        assertThat(vo.getHitCount()).isEqualTo(1);
        assertThat(vo.getHits().get(0).getMetricValue()).isEqualTo("25.5");
        assertThat(vo.getHits().get(0).isHit()).isTrue();
        assertThat(vo.getHits().get(1).isHit()).isFalse();
        assertThat(vo.getNote()).contains("命中 1 条");
    }

    @Test
    @DisplayName("删除不存在规则时拒绝，存在时删除并留痕")
    void shouldRemoveRule() {
        when(auditRuleMapper.selectById(5L)).thenReturn(null);
        assertThatThrownBy(() -> service.remove(5L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("规则不存在");

        SysAuditRule entity = rule(6L, "夜间突增", "NIGHT_COUNT", "GTE", "10");
        when(auditRuleMapper.selectById(6L)).thenReturn(entity);

        service.remove(6L);

        verify(auditRuleMapper).deleteById(6L);
        verify(auditService).record(eq("审计工作台"), eq("删除异常规则"),
                eq("sys_audit_rule"), eq("SUCCESS"), contains("夜间突增"));
    }

    @Test
    @DisplayName("命中规则可一键登记待跟进处置")
    void shouldFollowUpHitRule() {
        when(auditRuleMapper.selectById(1L)).thenReturn(rule(1L, "失败率偏高", "FAIL_RATE", "GTE", "20"));
        when(auditInsightService.analysis(null, null, null, null, null, null))
                .thenReturn(analysis(200, 51));
        when(auditDisposalService.save(any(AuditDisposalSaveRequest.class))).thenAnswer(invocation -> {
            AuditDisposalSaveRequest request = invocation.getArgument(0);
            AuditDisposalVO vo = new AuditDisposalVO();
            vo.setObjectLabel(request.getModule() + " · " + request.getTarget());
            return vo;
        });

        AuditDisposalVO vo = service.followUp(1L, null, null);

        assertThat(vo.getObjectLabel()).isEqualTo("审计规则 · sys_audit_rule#1");
        ArgumentCaptor<AuditDisposalSaveRequest> captor = ArgumentCaptor.forClass(AuditDisposalSaveRequest.class);
        verify(auditDisposalService).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(AuditDisposalService.STATUS_FOLLOW_UP);
        assertThat(captor.getValue().getRemark()).contains("当前 25.5").contains("阈值 20");
    }

    @Test
    @DisplayName("未命中或规则不存在时拒绝登记跟进")
    void shouldRejectFollowUp() {
        when(auditRuleMapper.selectById(9L)).thenReturn(null);
        assertThatThrownBy(() -> service.followUp(9L, null, null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("规则不存在");

        when(auditRuleMapper.selectById(2L)).thenReturn(rule(2L, "失败率极高", "FAIL_RATE", "GTE", "100"));
        when(auditInsightService.analysis(null, null, null, null, null, null))
                .thenReturn(analysis(200, 51));
        assertThatThrownBy(() -> service.followUp(2L, null, null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未命中");
        verify(auditDisposalService, never()).save(any());
    }

    private AuditAnalysisVO analysis(long total, long fail) {
        AuditSummaryVO summary = new AuditSummaryVO();
        summary.setTotal(total);
        summary.setFailCount(fail);
        AuditAnalysisVO analysis = new AuditAnalysisVO();
        analysis.setSummary(summary);
        analysis.setRangeLabel("2026-12-07 至 2026-12-13");
        return analysis;
    }

    private AuditRuleSaveRequest request(Long id, String name, String metric, String comparator,
                                         String threshold, Boolean enabled) {
        AuditRuleSaveRequest request = new AuditRuleSaveRequest();
        request.setId(id);
        request.setName(name);
        request.setMetric(metric);
        request.setComparator(comparator);
        request.setThreshold(new BigDecimal(threshold));
        request.setEnabled(enabled);
        return request;
    }

    private SysAuditRule rule(Long id, String name, String metric, String comparator, String threshold) {
        SysAuditRule entity = new SysAuditRule();
        entity.setId(id);
        entity.setName(name);
        entity.setMetric(metric);
        entity.setComparator(comparator);
        entity.setThreshold(new BigDecimal(threshold));
        entity.setEnabled(true);
        entity.setCreatedBy("auditadmin");
        return entity;
    }

    private void login() {
        LoginUser user = new LoginUser(1L, "auditadmin", "审计管理员", 1L,
                new ArrayList<>(List.of("AUDIT_ADMIN")), new ArrayList<>());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
        assertThat(CurrentUserHolder.get().getUsername()).isEqualTo("auditadmin");
    }
}
