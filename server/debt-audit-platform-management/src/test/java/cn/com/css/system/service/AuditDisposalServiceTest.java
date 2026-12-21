package cn.com.css.system.service;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.dto.AuditDisposalSaveRequest;
import cn.com.css.system.dto.AuditDisposalSlaVO;
import cn.com.css.system.dto.AuditDisposalVO;
import cn.com.css.system.entity.SysAuditDisposal;
import cn.com.css.system.mapper.AuditDisposalMapper;
import cn.com.css.system.service.impl.AuditDisposalServiceImpl;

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
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class AuditDisposalServiceTest {

    @Mock
    private AuditDisposalMapper auditDisposalMapper;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private AuditDisposalServiceImpl auditDisposalService;

    @Test
    @DisplayName("首次登记处置写入状态与说明并记录留痕")
    void shouldCreateDisposal() {
        when(auditDisposalMapper.selectOne(any())).thenReturn(null);
        when(auditDisposalMapper.insert(any(SysAuditDisposal.class))).thenAnswer(invocation -> {
            SysAuditDisposal entity = invocation.getArgument(0);
            entity.setId(11L);
            return 1;
        });

        AuditDisposalVO vo = auditDisposalService.save(request(" 用户管理 ", " sys_user#5 ", " CONFIRMED ", " 已核对 "));

        assertThat(vo.getId()).isEqualTo(11L);
        assertThat(vo.getModule()).isEqualTo("用户管理");
        assertThat(vo.getTarget()).isEqualTo("sys_user#5");
        assertThat(vo.getObjectLabel()).isEqualTo("用户管理 · sys_user#5");
        assertThat(vo.getStatus()).isEqualTo("CONFIRMED");
        assertThat(vo.getStatusLabel()).isEqualTo("已核查");
        assertThat(vo.getRemark()).isEqualTo("已核对");

        ArgumentCaptor<SysAuditDisposal> captor = ArgumentCaptor.forClass(SysAuditDisposal.class);
        verify(auditDisposalMapper).insert(captor.capture());
        assertThat(captor.getValue().getHandleTime()).isNotNull();
        assertThat(captor.getValue().getCreateTime()).isNotNull();
        assertThat(captor.getValue().getHandler()).isNotBlank();
        verify(auditService).record(eq("审计工作台"), eq("登记对象核查处置"), eq("用户管理 · sys_user#5"),
                eq("SUCCESS"), contains("已核查"));
    }

    @Test
    @DisplayName("重复登记覆盖原处置状态并留痕")
    void shouldUpdateExistingDisposal() {
        SysAuditDisposal existing = new SysAuditDisposal();
        existing.setId(11L);
        existing.setModule("用户管理");
        existing.setTarget("sys_user#5");
        existing.setStatus("FOLLOW_UP");
        existing.setCreateTime(LocalDateTime.of(2026, 12, 10, 9, 0));
        when(auditDisposalMapper.selectOne(any())).thenReturn(existing);

        AuditDisposalVO vo = auditDisposalService.save(request("用户管理", "sys_user#5", "FALSE_POSITIVE", "  "));

        assertThat(vo.getId()).isEqualTo(11L);
        assertThat(vo.getStatusLabel()).isEqualTo("误报");
        assertThat(vo.getRemark()).isNull();
        verify(auditDisposalMapper).updateById(existing);
        verify(auditDisposalMapper, never()).insert(any(SysAuditDisposal.class));
        verify(auditService).record(eq("审计工作台"), eq("更新对象核查处置"), eq("用户管理 · sys_user#5"),
                eq("SUCCESS"), contains("误报"));
    }

    @Test
    @DisplayName("处置记录列表回显状态名称与对象标签")
    void shouldListDisposals() {
        SysAuditDisposal entity = new SysAuditDisposal();
        entity.setId(5L);
        entity.setModule("用户授权");
        entity.setTarget("sys_role#2");
        entity.setStatus("FOLLOW_UP");
        entity.setRemark("待安全管理员复核");
        entity.setHandler("auditadmin");
        entity.setHandleTime(LocalDateTime.of(2026, 12, 13, 18, 0));
        when(auditDisposalMapper.selectList(any())).thenReturn(List.of(entity));

        List<AuditDisposalVO> list = auditDisposalService.list(null, "sys_role");

        assertThat(list).hasSize(1);
        assertThat(list.get(0).getObjectLabel()).isEqualTo("用户授权 · sys_role#2");
        assertThat(list.get(0).getStatusLabel()).isEqualTo("待跟进");
        assertThat(list.get(0).getHandler()).isEqualTo("auditadmin");
    }

    @Test
    @DisplayName("非法状态与空对象被拒绝")
    void shouldRejectInvalidDisposal() {
        assertThatThrownBy(() -> auditDisposalService.save(request("用户管理", "sys_user#5", "DONE", null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("处置状态仅支持");
        assertThatThrownBy(() -> auditDisposalService.save(request(" ", "sys_user#5", "CONFIRMED", null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("操作对象不能为空");
        assertThatThrownBy(() -> auditDisposalService.list("DONE", null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("处置状态仅支持");
    }

    @Test
    @DisplayName("撤销不存在的处置被拒绝")
    void shouldRejectMissingDisposal() {
        when(auditDisposalMapper.selectById(9L)).thenReturn(null);

        assertThatThrownBy(() -> auditDisposalService.remove(9L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("处置记录不存在");
    }

    @Test
    @DisplayName("时效看板聚合闭环率、超时时长与处理人统计")
    void shouldAggregateSla() {
        LocalDateTime now = LocalDateTime.now();
        when(auditDisposalMapper.selectList(null)).thenReturn(List.of(
                disposal(1L, "FOLLOW_UP", now.minusHours(50), null, "alice"),
                disposal(2L, "FOLLOW_UP", now.minusHours(2), null, "bob"),
                disposal(3L, "CONFIRMED", now.minusHours(10), now.minusHours(4), "alice"),
                disposal(4L, "FALSE_POSITIVE", now.minusHours(30), now.minusHours(29), "bob")));

        AuditDisposalSlaVO vo = auditDisposalService.sla(24);

        assertThat(vo.getSlaHours()).isEqualTo(24);
        assertThat(vo.getTotal()).isEqualTo(4);
        assertThat(vo.getFollowUpCount()).isEqualTo(2);
        assertThat(vo.getConfirmedCount()).isEqualTo(1);
        assertThat(vo.getFalsePositiveCount()).isEqualTo(1);
        assertThat(vo.getClosedCount()).isEqualTo(2);
        assertThat(vo.getCloseRate()).isEqualTo(50.0);
        assertThat(vo.getOverdueCount()).isEqualTo(1);
        assertThat(vo.getAvgCloseHours()).isEqualTo(3.5);
        assertThat(vo.getOldestPendingHours()).isGreaterThan(49);
        assertThat(vo.getOverdue()).hasSize(1);
        assertThat(vo.getOverdue().get(0).getId()).isEqualTo(1L);
        assertThat(vo.getOverdue().get(0).getPendingHours()).isGreaterThan(49);
        assertThat(vo.getHandlers()).hasSize(2);
        assertThat(vo.getHandlers().get(0).getHandler()).isEqualTo("alice");
        assertThat(vo.getHandlers().get(0).getOverdueCount()).isEqualTo(1);
        assertThat(vo.getHandlers().get(0).getAvgCloseHours()).isEqualTo(6.0);
        assertThat(vo.getNote()).contains("24").contains("只读");
        verify(auditService, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("空处置单返回零值且超时时长收敛到 1—720 小时")
    void shouldClampSlaHours() {
        when(auditDisposalMapper.selectList(null)).thenReturn(List.of());

        AuditDisposalSlaVO low = auditDisposalService.sla(0);
        AuditDisposalSlaVO high = auditDisposalService.sla(9999);

        assertThat(low.getSlaHours()).isEqualTo(1);
        assertThat(high.getSlaHours()).isEqualTo(720);
        assertThat(low.getTotal()).isZero();
        assertThat(low.getCloseRate()).isZero();
        assertThat(low.getAvgCloseHours()).isNull();
        assertThat(low.getOldestPendingHours()).isNull();
        assertThat(low.getOverdue()).isEmpty();
        assertThat(low.getHandlers()).isEmpty();
    }

    private SysAuditDisposal disposal(Long id, String status, LocalDateTime createTime,
                                      LocalDateTime handleTime, String handler) {
        SysAuditDisposal entity = new SysAuditDisposal();
        entity.setId(id);
        entity.setModule("用户管理");
        entity.setTarget("sys_user#" + id);
        entity.setStatus(status);
        entity.setCreateTime(createTime);
        entity.setHandleTime(handleTime);
        entity.setHandler(handler);
        return entity;
    }

    private AuditDisposalSaveRequest request(String module, String target, String status, String remark) {
        AuditDisposalSaveRequest request = new AuditDisposalSaveRequest();
        request.setModule(module);
        request.setTarget(target);
        request.setStatus(status);
        request.setRemark(remark);
        return request;
    }
}
