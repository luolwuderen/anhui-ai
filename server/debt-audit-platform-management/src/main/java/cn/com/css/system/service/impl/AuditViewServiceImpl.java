package cn.com.css.system.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.dto.AuditViewSaveRequest;
import cn.com.css.system.dto.AuditViewVO;
import cn.com.css.system.entity.SysAuditView;
import cn.com.css.system.mapper.AuditViewMapper;
import cn.com.css.system.service.AuditViewService;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * {@link AuditViewService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class AuditViewServiceImpl implements AuditViewService {

    private static final int MAX_VIEWS = 20;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final AuditViewMapper auditViewMapper;
    private final AuditService auditService;

    @Override
    public List<AuditViewVO> list() {
        return auditViewMapper.selectList(new QueryWrapper<SysAuditView>()
                        .orderByDesc("is_default").orderByDesc("update_time").orderByDesc("id"))
                .stream().map(this::toVO).toList();
    }

    @Transactional
    @Override
    public AuditViewVO create(AuditViewSaveRequest request) {
        String name = trimToNull(request.getName());
        if (name == null) {
            throw new BizException("视图名称不能为空");
        }
        if (name.length() > 32) {
            throw new BizException("视图名称最多 32 个字符");
        }
        LocalDate start = parseDate(request.getStartDate(), "开始日期");
        LocalDate end = parseDate(request.getEndDate(), "结束日期");
        if (start != null && end != null && start.isAfter(end)) {
            throw new BizException("开始日期不能晚于结束日期");
        }
        Long exists = auditViewMapper.selectCount(new QueryWrapper<SysAuditView>().eq("view_name", name));
        if (exists != null && exists > 0) {
            throw new BizException("视图名称已存在，请换一个名称");
        }
        Long total = auditViewMapper.selectCount(null);
        if (total != null && total >= MAX_VIEWS) {
            throw new BizException("检索视图最多保存 " + MAX_VIEWS + " 个，请先删除不再使用的视图");
        }

        LocalDateTime now = LocalDateTime.now();
        boolean asDefault = Boolean.TRUE.equals(request.getDefaultView());
        if (asDefault) {
            clearDefault(now);
        }
        SysAuditView entity = new SysAuditView();
        entity.setViewName(name);
        entity.setKeyword(trimToNull(request.getKeyword()));
        entity.setModule(trimToNull(request.getModule()));
        entity.setUsername(trimToNull(request.getUsername()));
        entity.setResult(trimToNull(request.getResult()));
        entity.setStartDate(start);
        entity.setEndDate(end);
        entity.setIsDefault(asDefault ? 1 : 0);
        entity.setCreateBy(currentUsername());
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        auditViewMapper.insert(entity);

        AuditViewVO vo = toVO(entity);
        auditService.record("审计工作台", "保存检索视图", name, "SUCCESS", vo.getConditionText());
        return vo;
    }

    @Transactional
    @Override
    public void remove(Long id) {
        SysAuditView view = require(id);
        auditViewMapper.deleteById(id);
        auditService.record("审计工作台", "删除检索视图", view.getViewName(), "SUCCESS", conditionText(view));
    }

    @Transactional
    @Override
    public AuditViewVO markDefault(Long id) {
        SysAuditView view = require(id);
        LocalDateTime now = LocalDateTime.now();
        clearDefault(now);
        view.setIsDefault(1);
        view.setUpdateTime(now);
        auditViewMapper.updateById(view);
        auditService.record("审计工作台", "设为默认检索视图", view.getViewName(), "SUCCESS", conditionText(view));
        return toVO(view);
    }

    private SysAuditView require(Long id) {
        SysAuditView view = id == null ? null : auditViewMapper.selectById(id);
        if (view == null) {
            throw new BizException("检索视图不存在或已被删除");
        }
        return view;
    }

    private void clearDefault(LocalDateTime now) {
        SysAuditView patch = new SysAuditView();
        patch.setIsDefault(0);
        patch.setUpdateTime(now);
        auditViewMapper.update(patch, new UpdateWrapper<SysAuditView>().eq("is_default", 1));
    }

    private AuditViewVO toVO(SysAuditView entity) {
        AuditViewVO vo = new AuditViewVO();
        vo.setId(entity.getId());
        vo.setName(entity.getViewName());
        vo.setKeyword(entity.getKeyword());
        vo.setModule(entity.getModule());
        vo.setUsername(entity.getUsername());
        vo.setResult(entity.getResult());
        vo.setStartDate(entity.getStartDate() == null ? null : entity.getStartDate().toString());
        vo.setEndDate(entity.getEndDate() == null ? null : entity.getEndDate().toString());
        vo.setDefaultView(entity.getIsDefault() != null && entity.getIsDefault() == 1);
        vo.setCreateBy(entity.getCreateBy());
        vo.setCreateTime(format(entity.getCreateTime()));
        vo.setUpdateTime(format(entity.getUpdateTime()));
        vo.setConditionText(conditionText(entity));
        return vo;
    }

    private String conditionText(SysAuditView view) {
        List<String> parts = new ArrayList<>();
        if (trimToNull(view.getKeyword()) != null) {
            parts.add("关键字「" + view.getKeyword().trim() + "」");
        }
        if (trimToNull(view.getModule()) != null) {
            parts.add("模块 " + view.getModule().trim());
        }
        if (trimToNull(view.getUsername()) != null) {
            parts.add("操作人 " + view.getUsername().trim());
        }
        if (trimToNull(view.getResult()) != null) {
            parts.add("结果 " + resultName(view.getResult()));
        }
        if (view.getStartDate() != null || view.getEndDate() != null) {
            parts.add((view.getStartDate() == null ? "不限" : view.getStartDate().toString())
                    + " 至 " + (view.getEndDate() == null ? "不限" : view.getEndDate().toString()));
        }
        return parts.isEmpty() ? "全部日志（近 7 日默认区间）" : String.join(" · ", parts);
    }

    private String resultName(String result) {
        return switch (result.trim()) {
            case "SUCCESS" -> "成功";
            case "FAIL" -> "失败";
            default -> result.trim();
        };
    }

    private LocalDate parseDate(String value, String label) {
        String text = trimToNull(value);
        if (text == null) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            throw new BizException(label + "格式不正确，应为 yyyy-MM-dd");
        }
    }

    private String format(LocalDateTime time) {
        return time == null ? null : time.format(TIME);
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
