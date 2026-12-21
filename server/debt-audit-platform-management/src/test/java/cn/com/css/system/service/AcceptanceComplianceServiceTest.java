package cn.com.css.system.service;

import cn.com.css.auth.LoginUser;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.dto.UpdateAcceptanceRequest;
import cn.com.css.system.dto.UpdateComplianceRequest;
import cn.com.css.system.entity.SysAcceptanceCase;
import cn.com.css.system.entity.SysComplianceItem;
import cn.com.css.system.mapper.SysAcceptanceCaseMapper;
import cn.com.css.system.mapper.SysComplianceItemMapper;
import cn.com.css.system.mapper.SysDictItemMapper;
import cn.com.css.system.service.impl.AcceptanceServiceImpl;
import cn.com.css.system.service.impl.ComplianceServiceImpl;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

@ExtendWith(MockitoExtension.class)
class AcceptanceComplianceServiceTest {

    @Mock
    private SysComplianceItemMapper itemMapper;
    @Mock
    private SysAcceptanceCaseMapper caseMapper;
    @Mock
    private SysDictItemMapper dictItemMapper;
    @Mock
    private AuditService auditService;

    private ComplianceService complianceService;
    private AcceptanceService acceptanceService;

    @BeforeEach
    void setUp() {
        complianceService = new ComplianceServiceImpl(itemMapper, dictItemMapper, auditService);
        acceptanceService = new AcceptanceServiceImpl(caseMapper, dictItemMapper, auditService);
        LoginUser user = new LoginUser(2L, "secadmin", "李安全", 1L, List.of("SEC_ADMIN"), List.of());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("等保自查统计按不适用剔除后计算符合率")
    void shouldComputeComplianceRate() {
        when(itemMapper.selectList(any())).thenReturn(List.of(
                item("PASS", "DONE"), item("PASS", "DONE"), item("NA", "NA"), item("FAIL", "OPEN")));

        var stats = complianceService.stats();

        assertThat(stats.getTotal()).isEqualTo(4);
        assertThat(stats.getPass()).isEqualTo(2);
        assertThat(stats.getNa()).isEqualTo(1);
        assertThat(stats.getRate()).isEqualByComparingTo("66.67");
    }

    @Test
    @DisplayName("更新自查结论时记录操作人并写审计")
    void shouldUpdateComplianceAndAudit() {
        SysComplianceItem item = item("FAIL", "OPEN");
        item.setId(8L);
        item.setClauseNo("BACKUP-01");
        when(itemMapper.selectById(8L)).thenReturn(item);
        UpdateComplianceRequest request = new UpdateComplianceRequest();
        request.setResult("PASS");
        request.setRectifyStatus("DONE");
        request.setOwner("运维管理员");

        complianceService.update(8L, request);

        ArgumentCaptor<SysComplianceItem> captor = ArgumentCaptor.forClass(SysComplianceItem.class);
        verify(itemMapper).updateById(captor.capture());
        assertThat(captor.getValue().getOperator()).isEqualTo("secadmin");
        verify(auditService).record(eq("等保自查"), eq("更新自查结论"), eq("BACKUP-01"),
                eq("SUCCESS"), anyString());
    }

    @Test
    @DisplayName("验收用例按已执行口径计算通过率，并记录执行时间")
    void shouldComputeAcceptanceRateAndSetExecuteTime() {
        when(caseMapper.selectList(any())).thenReturn(List.of(
                acceptance("PASS"), acceptance("PENDING"), acceptance("FAIL")));
        var stats = acceptanceService.stats();
        assertThat(stats.getTotal()).isEqualTo(3);
        assertThat(stats.getExecuted()).isEqualTo(2);
        assertThat(stats.getPassRate()).isEqualByComparingTo("50.00");

        SysAcceptanceCase entity = acceptance("PENDING");
        entity.setId(3L);
        entity.setCaseNo("AC-016");
        when(caseMapper.selectById(3L)).thenReturn(entity);
        UpdateAcceptanceRequest request = new UpdateAcceptanceRequest();
        request.setResult("PASS");
        request.setExecutor("测试组");
        acceptanceService.update(3L, request);

        ArgumentCaptor<SysAcceptanceCase> captor = ArgumentCaptor.forClass(SysAcceptanceCase.class);
        verify(caseMapper).updateById(captor.capture());
        assertThat(captor.getValue().getExecuteTime()).isNotNull();
        assertThat(captor.getValue().getExecutor()).isEqualTo("测试组");
    }

    private SysComplianceItem item(String result, String rectifyStatus) {
        SysComplianceItem item = new SysComplianceItem();
        item.setResult(result);
        item.setRectifyStatus(rectifyStatus);
        return item;
    }

    private SysAcceptanceCase acceptance(String result) {
        SysAcceptanceCase entity = new SysAcceptanceCase();
        entity.setResult(result);
        return entity;
    }
}
