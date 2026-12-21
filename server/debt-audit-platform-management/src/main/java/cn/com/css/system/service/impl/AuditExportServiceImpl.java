package cn.com.css.system.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.system.dto.AuditExportVO;
import cn.com.css.system.dto.AuditInsightQuery;
import cn.com.css.system.entity.SysAuditExport;
import cn.com.css.system.mapper.AuditExportMapper;
import cn.com.css.system.service.AuditExportService;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import static cn.com.css.system.service.AuditExportService.scopeLabel;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * {@link AuditExportService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class AuditExportServiceImpl implements AuditExportService {


    private static final int RECENT_LIMIT = 20;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final AuditExportMapper auditExportMapper;


    @Override
    public void record(AuditInsightQuery query, String scope, LocalDate startDay, LocalDate endDay,
                       long rowCount, String fileName) {
        SysAuditExport entity = new SysAuditExport();
        entity.setScope(scope);
        entity.setScopeLabel(scopeLabel(scope));
        entity.setKeyword(query.getKeyword());
        entity.setModule(query.getModule());
        entity.setUsername(query.getUsername());
        entity.setResult(query.getResult());
        entity.setStartDate(startDay);
        entity.setEndDate(endDay);
        entity.setRowCount((int) rowCount);
        entity.setFileName(fileName);
        entity.setOperator(currentUsername());
        entity.setCreateTime(LocalDateTime.now());
        auditExportMapper.insert(entity);
    }

    @Override
    public List<AuditExportVO> recent() {
        return auditExportMapper.selectList(new QueryWrapper<SysAuditExport>()
                        .orderByDesc("id").last("limit " + RECENT_LIMIT))
                .stream().map(this::toVO).toList();
    }

    private AuditExportVO toVO(SysAuditExport entity) {
        AuditExportVO vo = new AuditExportVO();
        vo.setId(entity.getId());
        vo.setScope(entity.getScope());
        vo.setScopeLabel(entity.getScopeLabel());
        vo.setKeyword(entity.getKeyword());
        vo.setModule(entity.getModule());
        vo.setUsername(entity.getUsername());
        vo.setResult(entity.getResult());
        vo.setStartDate(entity.getStartDate() == null ? null : entity.getStartDate().toString());
        vo.setEndDate(entity.getEndDate() == null ? null : entity.getEndDate().toString());
        vo.setRowCount(entity.getRowCount());
        vo.setFileName(entity.getFileName());
        vo.setOperator(entity.getOperator());
        vo.setCreateTime(entity.getCreateTime() == null ? null : entity.getCreateTime().format(TIME));
        vo.setConditionText(conditionText(entity));
        return vo;
    }

    private String conditionText(SysAuditExport entity) {
        List<String> parts = new ArrayList<>();
        if (entity.getScopeLabel() != null && !"全部".equals(entity.getScopeLabel())) {
            parts.add("范围 " + entity.getScopeLabel());
        }
        if (entity.getKeyword() != null) {
            parts.add("关键字「" + entity.getKeyword() + "」");
        }
        if (entity.getModule() != null) {
            parts.add("模块 " + entity.getModule());
        }
        if (entity.getUsername() != null) {
            parts.add("操作人 " + entity.getUsername());
        }
        if (entity.getResult() != null) {
            parts.add("结果 " + ("FAIL".equals(entity.getResult()) ? "失败" : "成功"));
        }
        if (entity.getStartDate() != null || entity.getEndDate() != null) {
            parts.add((entity.getStartDate() == null ? "不限" : entity.getStartDate().toString())
                    + " 至 " + (entity.getEndDate() == null ? "不限" : entity.getEndDate().toString()));
        }
        return parts.isEmpty() ? "全部日志" : String.join(" · ", parts);
    }

    private String currentUsername() {
        LoginUser user = CurrentUserHolder.getOrNull();
        return user == null ? "anonymous" : user.getUsername();
    }
}
