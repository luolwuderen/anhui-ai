package cn.com.css.system.service.impl;

import cn.com.css.common.exception.BizException;
import cn.com.css.common.tenant.TenantContext;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.dto.CreateParamRequest;
import cn.com.css.system.entity.SysAuditLog;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysAuditLogMapper;
import cn.com.css.system.mapper.SysParamMapper;
import cn.com.css.system.service.ParamService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * {@link ParamService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class ParamServiceImpl implements ParamService {

    private static final Set<String> PARAM_TYPES = Set.of("NUMBER", "DECIMAL", "TEXT", "SWITCH");
    private static final Set<String> CATEGORIES = Set.of("BUSINESS", "API", "SYSTEM");
    private static final String AUDIT_MODULE = "参数配置";

    private final SysParamMapper paramMapper;
    private final SysAuditLogMapper auditLogMapper;
    private final AuditService auditService;

    @Override
    public List<SysParam> list() {
        List<SysParam> defaults = TenantContext.runAs(TenantContext.DEFAULT_TENANT_ID, this::selectAll);
        long tenantId = TenantContext.currentTenantId();
        if (tenantId == TenantContext.DEFAULT_TENANT_ID) {
            return defaults;
        }
        Map<String, SysParam> overrides = selectAll().stream()
                .collect(Collectors.toMap(SysParam::getParamKey, Function.identity(), (left, right) -> left));
        List<SysParam> merged = new ArrayList<>();
        Set<String> keys = new LinkedHashSet<>();
        for (SysParam row : defaults) {
            merged.add(overrides.getOrDefault(row.getParamKey(), row));
            keys.add(row.getParamKey());
        }
        overrides.values().stream()
                .filter(row -> !keys.contains(row.getParamKey()))
                .forEach(merged::add);
        return merged;
    }

    @Transactional
    @Override
    public void update(Long id, String paramValue) {
        SysParam source = requireParam(id);
        String value = paramValue == null ? "" : paramValue.trim();
        validateValue(source, value);
        String before = currentValue(source);
        long tenantId = TenantContext.currentTenantId();
        if (tenantId == TenantContext.DEFAULT_TENANT_ID) {
            applyValue(source, value);
        } else {
            SysParam current = findByKey(source.getParamKey());
            if (current == null) {
                current = copyOf(source);
                current.setParamValue(value);
                current.setUpdateTime(LocalDateTime.now());
                paramMapper.insert(current);
            } else {
                applyValue(current, value);
            }
        }
        auditService.record(AUDIT_MODULE, "修改参数值", source.getParamKey(), "SUCCESS",
                "由「" + before + "」改为「" + value + "」");
    }

    @Transactional
    @Override
    public void reset(Long id) {
        SysParam source = requireParam(id);
        String defaultValue = source.getDefaultValue() == null ? "" : source.getDefaultValue();
        String before = currentValue(source);
        long tenantId = TenantContext.currentTenantId();
        if (tenantId == TenantContext.DEFAULT_TENANT_ID) {
            applyValue(source, defaultValue);
        } else {
            SysParam current = findByKey(source.getParamKey());
            if (current != null) {
                applyValue(current, defaultValue);
            }
        }
        auditService.record(AUDIT_MODULE, "恢复默认参数", source.getParamKey(), "SUCCESS",
                "由「" + before + "」恢复为默认值「" + defaultValue + "」");
    }

    /** 参数当前生效值：未覆盖时回落默认租户出厂值。 */
    private String currentValue(SysParam source) {
        if (TenantContext.currentTenantId() == TenantContext.DEFAULT_TENANT_ID) {
            return source.getParamValue() == null ? "" : source.getParamValue();
        }
        SysParam current = findByKey(source.getParamKey());
        String value = current == null ? source.getParamValue() : current.getParamValue();
        return value == null ? "" : value;
    }

    @Transactional
    @Override
    public SysParam create(CreateParamRequest request) {
        String key = trim(request.getParamKey());
        if (key.isEmpty()) {
            throw new BizException("请填写参数键");
        }
        if (key.length() > 100) {
            throw new BizException("参数键长度不能超过 100 个字符");
        }
        if (!key.matches("[A-Za-z0-9._-]+")) {
            throw new BizException("参数键只能包含字母、数字、点、下划线与中划线");
        }
        String name = trim(request.getParamName());
        if (name.isEmpty()) {
            throw new BizException("请填写参数名称");
        }
        String type = trim(request.getParamType()).toUpperCase();
        if (!PARAM_TYPES.contains(type)) {
            throw new BizException("参数类型仅支持整数、小数、文本、开关");
        }
        String category = trim(request.getCategory()).toUpperCase();
        if (!CATEGORIES.contains(category)) {
            throw new BizException("参数分类仅支持业务、接口、系统");
        }
        if (paramKeyExists(key)) {
            throw new BizException("参数键已存在：" + key);
        }
        String value = trim(request.getParamValue());
        String defaultValue = trim(request.getDefaultValue());
        if (value.isEmpty()) {
            throw new BizException("参数值不能为空");
        }
        if (defaultValue.isEmpty()) {
            throw new BizException("默认值不能为空");
        }
        SysParam param = new SysParam();
        param.setParamKey(key);
        param.setParamName(name);
        param.setParamValue(value);
        param.setDefaultValue(defaultValue);
        param.setParamType(type);
        param.setCategory(category);
        param.setRemark(trim(request.getRemark()));
        param.setUpdateTime(LocalDateTime.now());
        validateValue(param, value);
        validateValue(param, defaultValue);
        paramMapper.insert(param);
        auditService.record(AUDIT_MODULE, "新增参数", key, "SUCCESS",
                name + " · 参数值「" + value + "」，默认值「" + defaultValue + "」");
        return param;
    }

    @Override
    public List<SysAuditLog> changes(int limit) {
        int size = Math.max(1, Math.min(limit, 100));
        return auditLogMapper.selectList(new LambdaQueryWrapper<SysAuditLog>()
                .eq(SysAuditLog::getModule, AUDIT_MODULE)
                .orderByDesc(SysAuditLog::getId)
                .last("limit " + size));
    }

    private boolean paramKeyExists(String paramKey) {
        long current = paramMapper.selectCount(new LambdaQueryWrapper<SysParam>()
                .eq(SysParam::getParamKey, paramKey));
        if (current > 0) {
            return true;
        }
        if (TenantContext.currentTenantId() == TenantContext.DEFAULT_TENANT_ID) {
            return false;
        }
        long defaults = TenantContext.runAs(TenantContext.DEFAULT_TENANT_ID,
                () -> paramMapper.selectCount(new LambdaQueryWrapper<SysParam>()
                        .eq(SysParam::getParamKey, paramKey)));
        return defaults > 0;
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private List<SysParam> selectAll() {
        return paramMapper.selectList(new LambdaQueryWrapper<SysParam>()
                .orderByAsc(SysParam::getCategory).orderByAsc(SysParam::getId));
    }

    private SysParam findByKey(String paramKey) {
        return paramMapper.selectOne(new LambdaQueryWrapper<SysParam>()
                .eq(SysParam::getParamKey, paramKey)
                .last("limit 1"));
    }

    /** 列表行可能来自默认租户（未覆盖）或当前租户（已覆盖），两种情况都要能定位到源参数。 */
    private SysParam requireParam(Long id) {
        SysParam param = TenantContext.runAs(TenantContext.DEFAULT_TENANT_ID,
                () -> paramMapper.selectById(id));
        if (param == null) {
            param = paramMapper.selectById(id);
        }
        if (param == null) {
            throw new BizException("参数不存在");
        }
        return param;
    }

    private SysParam copyOf(SysParam source) {
        SysParam copy = new SysParam();
        copy.setParamKey(source.getParamKey());
        copy.setParamName(source.getParamName());
        copy.setDefaultValue(source.getDefaultValue());
        copy.setParamType(source.getParamType());
        copy.setCategory(source.getCategory());
        copy.setRemark(source.getRemark());
        return copy;
    }

    private void applyValue(SysParam param, String value) {
        param.setParamValue(value);
        param.setUpdateTime(LocalDateTime.now());
        paramMapper.updateById(param);
    }

    private void validateValue(SysParam param, String value) {
        if (value.isEmpty()) {
            throw new BizException("参数值不能为空");
        }
        switch (param.getParamType() == null ? "TEXT" : param.getParamType()) {
            case "NUMBER" -> {
                try {
                    Long.parseLong(value);
                } catch (NumberFormatException e) {
                    throw new BizException("该参数要求填写整数");
                }
            }
            case "DECIMAL" -> {
                try {
                    new BigDecimal(value);
                } catch (NumberFormatException e) {
                    throw new BizException("该参数要求填写数值");
                }
            }
            case "SWITCH" -> {
                if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
                    throw new BizException("开关参数只能为 true 或 false");
                }
            }
            default -> {
                // 文本参数不限制格式
            }
        }
    }
}
