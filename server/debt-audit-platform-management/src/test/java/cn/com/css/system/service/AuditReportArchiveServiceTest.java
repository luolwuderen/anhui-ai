package cn.com.css.system.service;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.dto.AuditAnalysisVO;
import cn.com.css.system.dto.AuditReportArchiveVO;
import cn.com.css.system.dto.AuditReportDetailVO;
import cn.com.css.system.dto.AuditSummaryVO;
import cn.com.css.system.entity.SysAuditReport;
import cn.com.css.system.mapper.AuditReportMapper;
import cn.com.css.system.service.impl.AuditReportArchiveServiceImpl;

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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class AuditReportArchiveServiceTest {

    @Mock
    private AuditReportMapper auditReportMapper;

    @InjectMocks
    private AuditReportArchiveServiceImpl auditReportArchiveService;

    @Test
    @DisplayName("报告归档保存区间、统计数字与完整 HTML 并返回归档 ID")
    void shouldArchiveReport() {
        AuditAnalysisVO analysis = new AuditAnalysisVO();
        analysis.setRangeLabel("2026-12-07 至 2026-12-13");
        AuditSummaryVO summary = new AuditSummaryVO();
        summary.setTotal(20);
        summary.setFailCount(2);
        analysis.setSummary(summary);
        when(auditReportMapper.insert(any(SysAuditReport.class))).thenAnswer(invocation -> {
            SysAuditReport entity = invocation.getArgument(0);
            entity.setId(7L);
            return 1;
        });

        Long id = auditReportArchiveService.record("登录", "用户管理", "auditadmin", "FAIL",
                LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 13), analysis, "<html>报告</html>");

        assertThat(id).isEqualTo(7L);
        ArgumentCaptor<SysAuditReport> captor = ArgumentCaptor.forClass(SysAuditReport.class);
        verify(auditReportMapper).insert(captor.capture());
        SysAuditReport entity = captor.getValue();
        assertThat(entity.getTitle()).isEqualTo("审计摘要报告");
        assertThat(entity.getRangeLabel()).isEqualTo("2026-12-07 至 2026-12-13");
        assertThat(entity.getKeyword()).isEqualTo("登录");
        assertThat(entity.getModule()).isEqualTo("用户管理");
        assertThat(entity.getUsername()).isEqualTo("auditadmin");
        assertThat(entity.getResult()).isEqualTo("FAIL");
        assertThat(entity.getStartDate()).isEqualTo(LocalDate.of(2026, 12, 7));
        assertThat(entity.getEndDate()).isEqualTo(LocalDate.of(2026, 12, 13));
        assertThat(entity.getTotalCount()).isEqualTo(20L);
        assertThat(entity.getFailCount()).isEqualTo(2L);
        assertThat(entity.getHtmlContent()).isEqualTo("<html>报告</html>");
        assertThat(entity.getGeneratedBy()).isNotBlank();
        assertThat(entity.getCreateTime()).isNotNull();
    }

    @Test
    @DisplayName("归档列表只返回元信息并生成条件摘要")
    void shouldListRecentArchives() {
        SysAuditReport entity = new SysAuditReport();
        entity.setId(12L);
        entity.setTitle("审计摘要报告");
        entity.setRangeLabel("2026-12-07 至 2026-12-13");
        entity.setModule("用户管理");
        entity.setResult("FAIL");
        entity.setTotalCount(20L);
        entity.setFailCount(2L);
        entity.setGeneratedBy("auditadmin");
        entity.setStartDate(LocalDate.of(2026, 12, 7));
        entity.setEndDate(LocalDate.of(2026, 12, 13));
        entity.setCreateTime(LocalDateTime.of(2026, 12, 13, 18, 30));
        when(auditReportMapper.selectList(any())).thenReturn(List.of(entity));

        List<AuditReportArchiveVO> list = auditReportArchiveService.recent();

        assertThat(list).hasSize(1);
        AuditReportArchiveVO vo = list.get(0);
        assertThat(vo.getId()).isEqualTo(12L);
        assertThat(vo.getTotalCount()).isEqualTo(20L);
        assertThat(vo.getFailCount()).isEqualTo(2L);
        assertThat(vo.getGeneratedBy()).isEqualTo("auditadmin");
        assertThat(vo.getCreateTime()).isEqualTo("2026-12-13 18:30:00");
        assertThat(vo.getConditionText()).contains("模块 用户管理").contains("结果 失败")
                .contains("2026-12-07 至 2026-12-13");
    }

    @Test
    @DisplayName("归档详情返回完整 HTML，缺失报告直接拒绝")
    void shouldReturnArchivedHtmlOrRejectMissing() {
        SysAuditReport entity = new SysAuditReport();
        entity.setId(12L);
        entity.setTitle("审计摘要报告");
        entity.setRangeLabel("2026-12-07 至 2026-12-13");
        entity.setTotalCount(20L);
        entity.setFailCount(2L);
        entity.setGeneratedBy("auditadmin");
        entity.setCreateTime(LocalDateTime.of(2026, 12, 13, 18, 30));
        entity.setHtmlContent("<html>归档报告</html>");
        when(auditReportMapper.selectById(12L)).thenReturn(entity);
        when(auditReportMapper.selectById(99L)).thenReturn(null);

        AuditReportDetailVO detail = auditReportArchiveService.detail(12L);

        assertThat(detail.getHtml()).isEqualTo("<html>归档报告</html>");
        assertThat(detail.getTotalCount()).isEqualTo(20L);
        assertThat(detail.getCreateTime()).isEqualTo("2026-12-13 18:30:00");
        assertThatThrownBy(() -> auditReportArchiveService.detail(99L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("报告不存在或已删除");
    }
}
