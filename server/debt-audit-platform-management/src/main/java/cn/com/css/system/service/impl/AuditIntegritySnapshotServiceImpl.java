package cn.com.css.system.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.dto.AuditChainBreakVO;
import cn.com.css.system.dto.AuditIntegritySnapshotVO;
import cn.com.css.system.dto.AuditIntegrityTrendVO;
import cn.com.css.system.dto.AuditIntegrityVO;
import cn.com.css.system.entity.SysAuditIntegritySnapshot;
import cn.com.css.system.mapper.AuditIntegritySnapshotMapper;
import cn.com.css.system.service.AuditIntegritySnapshotService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * {@link AuditIntegritySnapshotService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class AuditIntegritySnapshotServiceImpl implements AuditIntegritySnapshotService {

    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 100;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final AuditIntegritySnapshotMapper auditIntegritySnapshotMapper;
    private final AuditService auditService;

    @Override
    public AuditIntegritySnapshotVO record(AuditIntegrityVO integrity) {
        SysAuditIntegritySnapshot entity = new SysAuditIntegritySnapshot();
        entity.setTotal(integrity.getTotal());
        entity.setChecked(integrity.getChecked());
        entity.setLinkedCount(integrity.getLinkedCount());
        entity.setBrokenCount(integrity.getBrokenCount());
        entity.setFirstBrokenId(integrity.getFirstBrokenId());
        entity.setBreakIds(joinBreakIds(integrity.getBreaks()));
        entity.setGenesisOk(integrity.isGenesisOk());
        entity.setLimited(integrity.isLimited());
        entity.setStatus(integrity.getStatus());
        entity.setCheckedAt(LocalDateTime.now());
        entity.setOperator(currentUsername());
        auditIntegritySnapshotMapper.insert(entity);

        auditService.record("操作日志", "留存完整性快照", "sys_audit_integrity_snapshot", "SUCCESS",
                "状态：" + entity.getStatus() + "；校验条数：" + entity.getChecked()
                        + "；断点：" + entity.getBrokenCount());
        return toVO(entity);
    }

    @Override
    public AuditIntegrityTrendVO trend(Integer limit) {
        int size = limit == null ? DEFAULT_LIMIT : Math.max(1, Math.min(limit, MAX_LIMIT));
        List<SysAuditIntegritySnapshot> rows = auditIntegritySnapshotMapper.selectList(
                new LambdaQueryWrapper<SysAuditIntegritySnapshot>()
                        .orderByDesc(SysAuditIntegritySnapshot::getCheckedAt)
                        .orderByDesc(SysAuditIntegritySnapshot::getId)
                        .last("limit " + size));
        List<AuditIntegritySnapshotVO> snapshots = rows.stream().map(this::toVO).toList();

        AuditIntegrityTrendVO vo = new AuditIntegrityTrendVO();
        vo.setSnapshots(snapshots);
        long pass = snapshots.stream().filter(item -> "PASS".equals(item.getStatus())).count();
        vo.setPassCount(pass);
        vo.setFailCount(snapshots.size() - pass);
        if (!snapshots.isEmpty()) {
            AuditIntegritySnapshotVO latest = snapshots.get(0);
            vo.setLatestStatus(latest.getStatus());
            vo.setLatestCheckedAt(latest.getCheckedAt());
            if (snapshots.size() > 1) {
                AuditIntegritySnapshotVO previous = snapshots.get(1);
                long delta = latest.getBrokenCount() - previous.getBrokenCount();
                vo.setBrokenDelta(delta);
                vo.setWorsened(delta > 0
                        || ("FAIL".equals(latest.getStatus()) && "PASS".equals(previous.getStatus())));
            }
        }
        vo.setNote("按校验时间倒序展示最近 " + size + " 次留存快照；恶化指最近一次断点数增加或由通过转为失败；"
                + "快照仅在点击「校验并留存」时写入，页面浏览与只读校验不产生记录。");
        return vo;
    }

    private String joinBreakIds(List<AuditChainBreakVO> breaks) {
        if (breaks == null || breaks.isEmpty()) {
            return "";
        }
        return breaks.stream()
                .map(AuditChainBreakVO::getId)
                .filter(Objects::nonNull)
                .map(String::valueOf)
                .collect(Collectors.joining(","));
    }

    private AuditIntegritySnapshotVO toVO(SysAuditIntegritySnapshot entity) {
        AuditIntegritySnapshotVO vo = new AuditIntegritySnapshotVO();
        vo.setId(entity.getId());
        vo.setTotal(entity.getTotal() == null ? 0 : entity.getTotal());
        vo.setChecked(entity.getChecked() == null ? 0 : entity.getChecked());
        vo.setLinkedCount(entity.getLinkedCount() == null ? 0 : entity.getLinkedCount());
        vo.setBrokenCount(entity.getBrokenCount() == null ? 0 : entity.getBrokenCount());
        vo.setFirstBrokenId(entity.getFirstBrokenId());
        vo.setBreakIds(parseBreakIds(entity.getBreakIds()));
        vo.setGenesisOk(Boolean.TRUE.equals(entity.getGenesisOk()));
        vo.setLimited(Boolean.TRUE.equals(entity.getLimited()));
        vo.setStatus(entity.getStatus());
        vo.setCheckedAt(entity.getCheckedAt() == null ? null : entity.getCheckedAt().format(TIME));
        vo.setOperator(entity.getOperator());
        return vo;
    }

    private List<Long> parseBreakIds(String value) {
        List<Long> ids = new ArrayList<>();
        if (value == null || value.isBlank()) {
            return ids;
        }
        for (String part : value.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                try {
                    ids.add(Long.valueOf(trimmed));
                } catch (NumberFormatException ignored) {
                    // 历史脏数据直接跳过，避免影响趋势展示
                }
            }
        }
        return ids;
    }

    private String currentUsername() {
        LoginUser user = CurrentUserHolder.getOrNull();
        return user == null ? "anonymous" : user.getUsername();
    }
}
