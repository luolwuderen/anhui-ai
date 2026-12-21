package cn.com.css.system.service.impl;

import cn.com.css.common.exception.BizException;
import cn.com.css.common.tenant.TenantContext;
import cn.com.css.system.dto.TenantRequest;
import cn.com.css.system.entity.SysTenant;
import cn.com.css.system.mapper.SysTenantMapper;
import cn.com.css.system.service.TenantService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * {@link TenantService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class TenantServiceImpl implements TenantService {

    private static final int STATUS_ENABLED = 1;
    private static final int STATUS_DISABLED = 0;

    private final SysTenantMapper tenantMapper;

    @Override
    public List<SysTenant> list(String keyword, Integer status) {
        LambdaQueryWrapper<SysTenant> wrapper = new LambdaQueryWrapper<SysTenant>()
                .orderByAsc(SysTenant::getId);
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(SysTenant::getTenantCode, keyword)
                    .or().like(SysTenant::getTenantName, keyword));
        }
        if (status != null) {
            wrapper.eq(SysTenant::getStatus, status);
        }
        return tenantMapper.selectList(wrapper);
    }

    @Override
    public List<SysTenant> options() {
        return tenantMapper.selectList(new LambdaQueryWrapper<SysTenant>()
                .eq(SysTenant::getStatus, STATUS_ENABLED)
                .orderByAsc(SysTenant::getId));
    }

    @Override
    public SysTenant get(Long id) {
        return requireTenant(id);
    }

    @Transactional
    @Override
    public Long create(TenantRequest request) {
        checkCodeUnique(request.getTenantCode(), null);
        SysTenant tenant = new SysTenant();
        tenant.setTenantCode(request.getTenantCode().trim());
        tenant.setTenantName(request.getTenantName().trim());
        tenant.setStatus(request.getStatus() == null ? STATUS_ENABLED : request.getStatus());
        tenant.setRemark(request.getRemark());
        tenantMapper.insert(tenant);
        return tenant.getId();
    }

    @Transactional
    @Override
    public void update(Long id, TenantRequest request) {
        SysTenant tenant = requireTenant(id);
        String code = request.getTenantCode().trim();
        if (!code.equals(tenant.getTenantCode())) {
            checkCodeUnique(code, id);
            tenant.setTenantCode(code);
        }
        tenant.setTenantName(request.getTenantName().trim());
        tenant.setRemark(request.getRemark());
        if (request.getStatus() != null) {
            verifyStatus(id, request.getStatus());
            tenant.setStatus(request.getStatus());
        }
        tenantMapper.updateById(tenant);
    }

    @Transactional
    @Override
    public void changeStatus(Long id, Integer status) {
        requireTenant(id);
        if (status == null || (status != STATUS_ENABLED && status != STATUS_DISABLED)) {
            throw new BizException("租户状态取值不合法");
        }
        verifyStatus(id, status);
        tenantMapper.update(null, new LambdaUpdateWrapper<SysTenant>()
                .eq(SysTenant::getId, id)
                .set(SysTenant::getStatus, status));
    }

    /** 默认租户承载存量与平台初始化数据，停用会导致平台管理员无法切换回默认视图。 */
    private void verifyStatus(Long id, Integer status) {
        if (status == STATUS_DISABLED && id != null && id == TenantContext.DEFAULT_TENANT_ID) {
            throw new BizException("默认租户不可停用");
        }
    }

    private SysTenant requireTenant(Long id) {
        SysTenant tenant = tenantMapper.selectById(id);
        if (tenant == null) {
            throw new BizException("租户不存在");
        }
        return tenant;
    }

    private void checkCodeUnique(String code, Long excludeId) {
        Long count = tenantMapper.selectCount(new LambdaQueryWrapper<SysTenant>()
                .eq(SysTenant::getTenantCode, code.trim())
                .ne(excludeId != null, SysTenant::getId, excludeId));
        if (count != null && count > 0) {
            throw new BizException("租户编码已存在");
        }
    }
}
