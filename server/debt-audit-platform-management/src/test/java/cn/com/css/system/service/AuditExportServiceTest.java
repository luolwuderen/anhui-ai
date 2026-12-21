package cn.com.css.system.service;

import cn.com.css.system.dto.AuditExportVO;
import cn.com.css.system.dto.AuditInsightQuery;
import cn.com.css.system.entity.SysAuditExport;
import cn.com.css.system.mapper.AuditExportMapper;
import cn.com.css.system.service.impl.AuditExportServiceImpl;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class AuditExportServiceTest {

    @Mock
    private AuditExportMapper auditExportMapper;

    @InjectMocks
    private AuditExportServiceImpl auditExportService;

    @Test
    @DisplayName("导出记录保存范围与条数，并生成条件摘要")
    void shouldRecordExport() {
        AuditInsightQuery query = new AuditInsightQuery();
        query.setKeyword("登录");
        query.setResult("FAIL");

        auditExportService.record(query, AuditExportService.SCOPE_FAIL,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 13), 8, "审计日志-仅失败-2026-12-13.csv");

        ArgumentCaptor<SysAuditExport> captor = ArgumentCaptor.forClass(SysAuditExport.class);
        verify(auditExportMapper).insert(captor.capture());
        SysAuditExport entity = captor.getValue();
        assertThat(entity.getScope()).isEqualTo("FAIL");
        assertThat(entity.getScopeLabel()).isEqualTo("仅失败");
        assertThat(entity.getRowCount()).isEqualTo(8);
        assertThat(entity.getOperator()).isNotBlank();
        assertThat(entity.getCreateTime()).isNotNull();
        assertThat(entity.getStartDate()).isEqualTo(LocalDate.of(2026, 12, 1));
    }

    @Test
    @DisplayName("最近导出记录按条件生成摘要并回显范围")
    void shouldListRecentExports() {
        SysAuditExport entity = new SysAuditExport();
        entity.setId(12L);
        entity.setScope("NIGHT");
        entity.setScopeLabel("仅非工作时间");
        entity.setModule("用户管理");
        entity.setRowCount(3);
        entity.setFileName("审计日志-仅非工作时间-2026-12-13.csv");
        entity.setOperator("auditadmin");
        entity.setStartDate(LocalDate.of(2026, 12, 1));
        entity.setEndDate(LocalDate.of(2026, 12, 13));
        entity.setCreateTime(LocalDateTime.of(2026, 12, 13, 18, 30));
        when(auditExportMapper.selectList(any())).thenReturn(List.of(entity));

        List<AuditExportVO> list = auditExportService.recent();

        assertThat(list).hasSize(1);
        AuditExportVO vo = list.get(0);
        assertThat(vo.getScope()).isEqualTo("NIGHT");
        assertThat(vo.getScopeLabel()).isEqualTo("仅非工作时间");
        assertThat(vo.getRowCount()).isEqualTo(3);
        assertThat(vo.getCreateTime()).isEqualTo("2026-12-13 18:30:00");
        assertThat(vo.getConditionText()).contains("范围 仅非工作时间").contains("模块 用户管理")
                .contains("2026-12-01 至 2026-12-13");
    }
}
