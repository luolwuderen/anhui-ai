package cn.com.css.system.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.dto.AuditDisposalHandlerStatVO;
import cn.com.css.system.dto.AuditDisposalOverdueVO;
import cn.com.css.system.dto.AuditDisposalSaveRequest;
import cn.com.css.system.dto.AuditDisposalSlaVO;
import cn.com.css.system.dto.AuditDisposalVO;
import cn.com.css.system.entity.SysAuditDisposal;
import cn.com.css.system.mapper.AuditDisposalMapper;
import cn.com.css.system.service.AuditDisposalService;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static cn.com.css.system.service.AuditDisposalService.statusLabel;
import static cn.com.css.system.service.AuditDisposalService.validStatus;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link AuditDisposalService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class AuditDisposalServiceImpl implements AuditDisposalService {


    private static final int LIST_LIMIT = 50;
    private static final int REMARK_LIMIT = 255;
    private static final int DEFAULT_SLA_HOURS = 24;
    private static final int MAX_SLA_HOURS = 720;
    private static final int OVERDUE_LIMIT = 6;
    private static final int HANDLER_LIMIT = 8;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final AuditDisposalMapper auditDisposalMapper;
    private final AuditService auditService;



    @Override
    public List<AuditDisposalVO> list(String status, String keyword) {
        String filterStatus = trimToNull(status);
        if (filterStatus != null && !validStatus(filterStatus)) {
            throw new BizException("处置状态仅支持待跟进、已核查或误报");
        }
        String text = trimToNull(keyword);
        QueryWrapper<SysAuditDisposal> wrapper = new QueryWrapper<>();
        if (filterStatus != null) {
            wrapper.eq("status", filterStatus);
        }
        if (text != null) {
            wrapper.and(w -> w.like("module", text).or().like("target", text));
        }
        wrapper.orderByDesc("handle_time").orderByDesc("id").last("limit " + LIST_LIMIT);
        return auditDisposalMapper.selectList(wrapper).stream().map(this::toVO).toList();
    }

    @Transactional
    @Override
    public AuditDisposalVO save(AuditDisposalSaveRequest request) {
        String module = trimToNull(request.getModule());
        String target = trimToNull(request.getTarget());
        if (module == null || target == null) {
            throw new BizException("操作对象不能为空");
        }
        String status = trimToNull(request.getStatus());
        if (!validStatus(status)) {
            throw new BizException("处置状态仅支持待跟进、已核查或误报");
        }
        String remark = trimToNull(request.getRemark());
        if (remark != null && remark.length() > REMARK_LIMIT) {
            throw new BizException("处置说明最多 " + REMARK_LIMIT + " 个字符");
        }

        LocalDateTime now = LocalDateTime.now();
        SysAuditDisposal entity = auditDisposalMapper.selectOne(new QueryWrapper<SysAuditDisposal>()
                .eq("module", module).eq("target", target).last("limit 1"));
        boolean created = entity == null;
        if (created) {
            entity = new SysAuditDisposal();
            entity.setModule(module);
            entity.setTarget(target);
            entity.setCreateTime(now);
        }
        entity.setStatus(status);
        entity.setRemark(remark);
        entity.setHandler(currentUsername());
        entity.setHandleTime(now);
        if (created) {
            auditDisposalMapper.insert(entity);
        } else {
            auditDisposalMapper.updateById(entity);
        }

        auditService.record("审计工作台", created ? "登记对象核查处置" : "更新对象核查处置",
                module + " · " + target, "SUCCESS",
                "状态：" + statusLabel(status) + (remark == null ? "" : "；说明：" + remark));
        return toVO(entity);
    }

    @Transactional
    @Override
    public void remove(Long id) {
        SysAuditDisposal entity = id == null ? null : auditDisposalMapper.selectById(id);
        if (entity == null) {
            throw new BizException("处置记录不存在或已被撤销");
        }
        auditDisposalMapper.deleteById(id);
        auditService.record("审计工作台", "撤销对象核查处置",
                entity.getModule() + " · " + entity.getTarget(), "SUCCESS",
                "原状态：" + statusLabel(entity.getStatus()));
    }

    @Override
    public AuditDisposalSlaVO sla(Integer slaHours) {
        int hours = slaHours == null ? DEFAULT_SLA_HOURS
                : Math.max(1, Math.min(slaHours, MAX_SLA_HOURS));
        List<SysAuditDisposal> rows = auditDisposalMapper.selectList(null);
        LocalDateTime now = LocalDateTime.now();

        AuditDisposalSlaVO vo = new AuditDisposalSlaVO();
        vo.setSlaHours(hours);
        vo.setTotal(rows.size());

        List<AuditDisposalOverdueVO> overdue = new ArrayList<>();
        Map<String, HandlerAccumulator> handlerStats = new LinkedHashMap<>();
        double closeHoursSum = 0;
        long closeHoursCount = 0;
        Double oldestPending = null;
        for (SysAuditDisposal row : rows) {
            boolean followUp = STATUS_FOLLOW_UP.equals(row.getStatus());
            boolean closed = STATUS_CONFIRMED.equals(row.getStatus())
                    || STATUS_FALSE_POSITIVE.equals(row.getStatus());
            if (STATUS_FOLLOW_UP.equals(row.getStatus())) {
                vo.setFollowUpCount(vo.getFollowUpCount() + 1);
            } else if (STATUS_CONFIRMED.equals(row.getStatus())) {
                vo.setConfirmedCount(vo.getConfirmedCount() + 1);
            } else if (STATUS_FALSE_POSITIVE.equals(row.getStatus())) {
                vo.setFalsePositiveCount(vo.getFalsePositiveCount() + 1);
            }
            if (closed) {
                vo.setClosedCount(vo.getClosedCount() + 1);
            }

            Double pendingHours = null;
            if (followUp && row.getCreateTime() != null) {
                pendingHours = round1(Duration.between(row.getCreateTime(), now).toMinutes() / 60.0);
                if (oldestPending == null || pendingHours > oldestPending) {
                    oldestPending = pendingHours;
                }
            }
            boolean isOverdue = pendingHours != null && pendingHours >= hours;
            if (isOverdue) {
                vo.setOverdueCount(vo.getOverdueCount() + 1);
                overdue.add(overdueVO(row, pendingHours));
            }

            Double closeHours = null;
            if (closed && row.getCreateTime() != null && row.getHandleTime() != null) {
                closeHours = round1(Duration.between(row.getCreateTime(), row.getHandleTime()).toMinutes() / 60.0);
                closeHoursSum += closeHours;
                closeHoursCount++;
            }

            HandlerAccumulator acc = handlerStats.computeIfAbsent(
                    row.getHandler() == null || row.getHandler().isBlank() ? "未登记" : row.getHandler(),
                    HandlerAccumulator::new);
            acc.total++;
            if (closed) {
                acc.closedCount++;
            }
            if (followUp) {
                acc.followUpCount++;
            }
            if (isOverdue) {
                acc.overdueCount++;
            }
            if (closeHours != null) {
                acc.closeHoursSum += closeHours;
                acc.closeHoursCount++;
            }
        }

        overdue.sort(Comparator.comparingDouble(AuditDisposalOverdueVO::getPendingHours).reversed());
        vo.setOverdue(overdue.stream().limit(OVERDUE_LIMIT).toList());
        vo.setHandlers(handlerStats.values().stream()
                .map(HandlerAccumulator::toVO)
                .sorted(Comparator.comparingLong(AuditDisposalHandlerStatVO::getTotal).reversed())
                .limit(HANDLER_LIMIT)
                .toList());
        vo.setCloseRate(rows.isEmpty() ? 0 : round1(vo.getClosedCount() * 100.0 / rows.size()));
        vo.setAvgCloseHours(closeHoursCount == 0 ? null : round1(closeHoursSum / closeHoursCount));
        vo.setOldestPendingHours(oldestPending);
        vo.setGeneratedAt(now.format(TIME));
        vo.setNote("统计范围为 sys_audit_disposal 全量处置单（同一对象只保留最新一条）；"
                + "闭环指已核查或误报；待跟进超过 " + hours + " 小时计入超时，超时清单最多展示 "
                + OVERDUE_LIMIT + " 条、处理人最多展示 " + HANDLER_LIMIT + " 位；看板只读，不写审计留痕。");
        return vo;
    }

    private AuditDisposalOverdueVO overdueVO(SysAuditDisposal row, double pendingHours) {
        AuditDisposalOverdueVO vo = new AuditDisposalOverdueVO();
        vo.setId(row.getId());
        vo.setModule(row.getModule());
        vo.setTarget(row.getTarget());
        vo.setObjectLabel(row.getModule() + " · " + row.getTarget());
        vo.setHandler(row.getHandler());
        vo.setCreateTime(row.getCreateTime() == null ? null : row.getCreateTime().format(TIME));
        vo.setPendingHours(pendingHours);
        vo.setRemark(row.getRemark());
        return vo;
    }

    private static double round1(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    private static final class HandlerAccumulator {
        private final String handler;
        private long total;
        private long closedCount;
        private long followUpCount;
        private long overdueCount;
        private double closeHoursSum;
        private long closeHoursCount;

        private HandlerAccumulator(String handler) {
            this.handler = handler;
        }

        private AuditDisposalHandlerStatVO toVO() {
            AuditDisposalHandlerStatVO vo = new AuditDisposalHandlerStatVO();
            vo.setHandler(handler);
            vo.setTotal(total);
            vo.setClosedCount(closedCount);
            vo.setFollowUpCount(followUpCount);
            vo.setOverdueCount(overdueCount);
            vo.setAvgCloseHours(closeHoursCount == 0 ? null : round1(closeHoursSum / closeHoursCount));
            return vo;
        }
    }

    private AuditDisposalVO toVO(SysAuditDisposal entity) {
        AuditDisposalVO vo = new AuditDisposalVO();
        vo.setId(entity.getId());
        vo.setModule(entity.getModule());
        vo.setTarget(entity.getTarget());
        vo.setObjectLabel(entity.getModule() + " · " + entity.getTarget());
        vo.setStatus(entity.getStatus());
        vo.setStatusLabel(statusLabel(entity.getStatus()));
        vo.setRemark(entity.getRemark());
        vo.setHandler(entity.getHandler());
        vo.setHandleTime(entity.getHandleTime());
        vo.setCreateTime(entity.getCreateTime());
        return vo;
    }

    private String currentUsername() {
        LoginUser user = CurrentUserHolder.getOrNull();
        return user == null ? "anonymous" : user.getUsername();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        return text.isEmpty() ? null : text;
    }
}
