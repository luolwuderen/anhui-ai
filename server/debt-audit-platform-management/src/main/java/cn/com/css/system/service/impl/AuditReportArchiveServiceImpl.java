package cn.com.css.system.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.dto.AuditAnalysisVO;
import cn.com.css.system.dto.AuditReportArchiveVO;
import cn.com.css.system.dto.AuditReportDetailVO;
import cn.com.css.system.dto.AuditSummaryVO;
import cn.com.css.system.entity.SysAuditReport;
import cn.com.css.system.mapper.AuditReportMapper;
import cn.com.css.system.service.AuditReportArchiveService;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * {@link AuditReportArchiveService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class AuditReportArchiveServiceImpl implements AuditReportArchiveService {

    private static final int RECENT_LIMIT = 20;
    private static final String TITLE = "审计摘要报告";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final AuditReportMapper auditReportMapper;

    @Override
    public Long record(String keyword, String module, String username, String result,
                       LocalDate startDay, LocalDate endDay, AuditAnalysisVO analysis, String html) {
        AuditSummaryVO summary = analysis.getSummary();
        SysAuditReport entity = new SysAuditReport();
        entity.setTitle(TITLE);
        entity.setRangeLabel(analysis.getRangeLabel());
        entity.setKeyword(keyword);
        entity.setModule(module);
        entity.setUsername(username);
        entity.setResult(result);
        entity.setStartDate(startDay);
        entity.setEndDate(endDay);
        entity.setTotalCount(summary == null ? 0L : summary.getTotal());
        entity.setFailCount(summary == null ? 0L : summary.getFailCount());
        entity.setHtmlContent(html);
        entity.setGeneratedBy(currentUsername());
        entity.setCreateTime(LocalDateTime.now());
        auditReportMapper.insert(entity);
        return entity.getId();
    }

    @Override
    public List<AuditReportArchiveVO> recent() {
        return auditReportMapper.selectList(new QueryWrapper<SysAuditReport>()
                        .orderByDesc("id").last("limit " + RECENT_LIMIT))
                .stream().map(this::toVO).toList();
    }

    @Override
    public SysAuditReport load(Long id) {
        SysAuditReport entity = id == null ? null : auditReportMapper.selectById(id);
        if (entity == null) {
            throw new BizException("报告不存在或已删除");
        }
        return entity;
    }

    @Override
    public AuditReportDetailVO detail(Long id) {
        SysAuditReport entity = load(id);
        AuditReportDetailVO vo = new AuditReportDetailVO();
        vo.setId(entity.getId());
        vo.setTitle(entity.getTitle());
        vo.setRangeLabel(entity.getRangeLabel());
        vo.setTotalCount(entity.getTotalCount() == null ? 0L : entity.getTotalCount());
        vo.setFailCount(entity.getFailCount() == null ? 0L : entity.getFailCount());
        vo.setGeneratedBy(entity.getGeneratedBy());
        vo.setCreateTime(entity.getCreateTime() == null ? null : entity.getCreateTime().format(TIME));
        vo.setConditionText(conditionText(entity));
        vo.setHtml(entity.getHtmlContent());
        return vo;
    }

    @Override
    public AuditReportArchiveVO toVO(SysAuditReport entity) {
        AuditReportArchiveVO vo = new AuditReportArchiveVO();
        vo.setId(entity.getId());
        vo.setTitle(entity.getTitle());
        vo.setRangeLabel(entity.getRangeLabel());
        vo.setKeyword(entity.getKeyword());
        vo.setModule(entity.getModule());
        vo.setUsername(entity.getUsername());
        vo.setResult(entity.getResult());
        vo.setStartDate(entity.getStartDate() == null ? null : entity.getStartDate().toString());
        vo.setEndDate(entity.getEndDate() == null ? null : entity.getEndDate().toString());
        vo.setTotalCount(entity.getTotalCount());
        vo.setFailCount(entity.getFailCount());
        vo.setGeneratedBy(entity.getGeneratedBy());
        vo.setCreateTime(entity.getCreateTime() == null ? null : entity.getCreateTime().format(TIME));
        vo.setConditionText(conditionText(entity));
        return vo;
    }

    private String conditionText(SysAuditReport entity) {
        List<String> parts = new ArrayList<>();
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
