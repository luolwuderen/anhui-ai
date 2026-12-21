package cn.com.css.system.service;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.dto.AuditChainBreakVO;
import cn.com.css.system.dto.AuditIntegritySnapshotVO;
import cn.com.css.system.dto.AuditIntegrityTrendVO;
import cn.com.css.system.dto.AuditIntegrityVO;
import cn.com.css.system.entity.SysAuditIntegritySnapshot;
import cn.com.css.system.mapper.AuditIntegritySnapshotMapper;
import cn.com.css.system.service.impl.AuditIntegritySnapshotServiceImpl;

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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@ExtendWith(MockitoExtension.class)
@DisplayName("完整性校验快照：留存、趋势聚合与恶化标记")
class AuditIntegritySnapshotServiceTest {

    @Mock
    private AuditIntegritySnapshotMapper auditIntegritySnapshotMapper;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private AuditIntegritySnapshotServiceImpl service;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("留存快照写入校验口径、断点日志并写审计留痕")
    void shouldRecordSnapshot() {
        login();
        when(auditIntegritySnapshotMapper.insert(any(SysAuditIntegritySnapshot.class))).thenAnswer(invocation -> {
            SysAuditIntegritySnapshot entity = invocation.getArgument(0);
            entity.setId(7L);
            return 1;
        });

        AuditIntegritySnapshotVO vo = service.record(integrity(1, 22L, 25L));

        assertThat(vo.getId()).isEqualTo(7L);
        assertThat(vo.getStatus()).isEqualTo("FAIL");
        assertThat(vo.getBrokenCount()).isEqualTo(1);
        assertThat(vo.getBreakIds()).containsExactly(22L, 25L);
        assertThat(vo.getOperator()).isEqualTo("auditadmin");
        assertThat(vo.getCheckedAt()).isNotBlank();

        ArgumentCaptor<SysAuditIntegritySnapshot> captor =
                ArgumentCaptor.forClass(SysAuditIntegritySnapshot.class);
        verify(auditIntegritySnapshotMapper).insert(captor.capture());
        assertThat(captor.getValue().getBreakIds()).isEqualTo("22,25");
        assertThat(captor.getValue().getCheckedAt()).isNotNull();
        verify(auditService).record(eq("操作日志"), eq("留存完整性快照"),
                eq("sys_audit_integrity_snapshot"), eq("SUCCESS"), contains("断点：1"));
    }

    @Test
    @DisplayName("趋势按时间倒序聚合通过/失败并标记恶化")
    void shouldAggregateTrend() {
        when(auditIntegritySnapshotMapper.selectList(any())).thenReturn(List.of(
                snapshot(2L, "FAIL", 2),
                snapshot(1L, "PASS", 0)));

        AuditIntegrityTrendVO vo = service.trend(10);

        assertThat(vo.getSnapshots()).hasSize(2);
        assertThat(vo.getPassCount()).isEqualTo(1);
        assertThat(vo.getFailCount()).isEqualTo(1);
        assertThat(vo.getLatestStatus()).isEqualTo("FAIL");
        assertThat(vo.isWorsened()).isTrue();
        assertThat(vo.getBrokenDelta()).isEqualTo(2);
        assertThat(vo.getNote()).contains("仅");
    }

    @Test
    @DisplayName("无快照时趋势返回空列表且不标记恶化")
    void shouldReturnEmptyTrend() {
        when(auditIntegritySnapshotMapper.selectList(any())).thenReturn(List.of());

        AuditIntegrityTrendVO vo = service.trend(null);

        assertThat(vo.getSnapshots()).isEmpty();
        assertThat(vo.getPassCount()).isZero();
        assertThat(vo.getFailCount()).isZero();
        assertThat(vo.isWorsened()).isFalse();
    }

    private AuditIntegrityVO integrity(long brokenCount, Long... breakIds) {
        AuditIntegrityVO vo = new AuditIntegrityVO();
        vo.setTotal(10);
        vo.setChecked(10);
        vo.setLinkedCount(10 - brokenCount);
        vo.setBrokenCount(brokenCount);
        vo.setFirstBrokenId(breakIds.length == 0 ? null : breakIds[0]);
        vo.setGenesisOk(true);
        vo.setLimited(false);
        vo.setStatus(brokenCount == 0 ? "PASS" : "FAIL");
        vo.setBreaks(breaks(breakIds));
        return vo;
    }

    private List<AuditChainBreakVO> breaks(Long... ids) {
        List<AuditChainBreakVO> rows = new ArrayList<>();
        for (Long id : ids) {
            AuditChainBreakVO row = new AuditChainBreakVO();
            row.setId(id);
            rows.add(row);
        }
        return rows;
    }

    private SysAuditIntegritySnapshot snapshot(Long id, String status, long brokenCount) {
        SysAuditIntegritySnapshot entity = new SysAuditIntegritySnapshot();
        entity.setId(id);
        entity.setTotal(10L);
        entity.setChecked(10L);
        entity.setLinkedCount(10L - brokenCount);
        entity.setBrokenCount(brokenCount);
        entity.setGenesisOk(true);
        entity.setLimited(false);
        entity.setStatus(status);
        entity.setCheckedAt(LocalDateTime.now().minusMinutes(id));
        entity.setOperator("auditadmin");
        entity.setBreakIds(brokenCount == 0 ? "" : "22");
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
