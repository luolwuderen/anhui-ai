package cn.com.css.open.service.impl;

import cn.com.css.common.exception.BizException;
import cn.com.css.common.tenant.TenantContext;
import cn.com.css.open.dto.OpenAppRequest;
import cn.com.css.open.dto.OpenAppSecretVO;
import cn.com.css.open.dto.OpenAppVO;
import cn.com.css.open.entity.SysOpenApp;
import cn.com.css.open.mapper.SysOpenAppMapper;
import cn.com.css.open.service.OpenApiSettingService;
import cn.com.css.open.service.OpenAppService;
import cn.com.css.system.entity.SysTenant;
import cn.com.css.system.mapper.SysTenantMapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link OpenAppService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class OpenAppServiceImpl implements OpenAppService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int APP_KEY_BYTES = 12;
    private static final int APP_SECRET_BYTES = 24;

    private final SysOpenAppMapper appMapper;
    private final SysTenantMapper tenantMapper;
    private final OpenApiSettingService settingService;

    @Override
    public List<OpenAppVO> list(String keyword, Integer status) {
        LambdaQueryWrapper<SysOpenApp> wrapper = new LambdaQueryWrapper<SysOpenApp>()
                .orderByAsc(SysOpenApp::getId);
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(SysOpenApp::getAppName, keyword)
                    .or().like(SysOpenApp::getAppKey, keyword));
        }
        if (status != null) {
            wrapper.eq(SysOpenApp::getStatus, status);
        }
        List<SysOpenApp> rows = appMapper.selectList(wrapper);
        Map<Long, String> tenantNames = tenantNames();
        int defaultLimit = settingService.current().rateLimitDefault();
        return rows.stream().map(app -> toVO(app, tenantNames.get(app.getTenantId()), defaultLimit)).toList();
    }

    @Override
    public List<SysTenant> tenantOptions() {
        return tenantMapper.selectList(new LambdaQueryWrapper<SysTenant>()
                .eq(SysTenant::getStatus, 1)
                .orderByAsc(SysTenant::getId));
    }

    @Transactional
    @Override
    public OpenAppSecretVO create(OpenAppRequest request, Long operatorId) {
        requireTenant(request.getTenantId());
        SysOpenApp app = new SysOpenApp();
        app.setAppKey(generateAppKey());
        String secret = generateSecret();
        app.setAppSecretHash(hash(app.getAppKey(), secret));
        app.setAppName(request.getAppName().trim());
        app.setTenantId(request.getTenantId());
        app.setStatus(request.getStatus() == null ? SysOpenApp.STATUS_ENABLED : request.getStatus());
        app.setRateLimitQps(request.getRateLimitQps());
        app.setRemark(trimToNull(request.getRemark()));
        app.setCreateBy(operatorId);
        app.setCreateTime(LocalDateTime.now());
        app.setUpdateTime(LocalDateTime.now());
        appMapper.insert(app);
        return new OpenAppSecretVO(app.getId(), app.getAppKey(), secret);
    }

    @Transactional
    @Override
    public void update(Long id, OpenAppRequest request) {
        SysOpenApp app = requireApp(id);
        requireTenant(request.getTenantId());
        app.setAppName(request.getAppName().trim());
        app.setTenantId(request.getTenantId());
        app.setRateLimitQps(request.getRateLimitQps());
        app.setRemark(trimToNull(request.getRemark()));
        if (request.getStatus() != null) {
            app.setStatus(request.getStatus());
        }
        app.setUpdateTime(LocalDateTime.now());
        appMapper.updateById(app);
    }

    @Transactional
    @Override
    public void changeStatus(Long id, Integer status) {
        if (status == null || (status != SysOpenApp.STATUS_ENABLED && status != SysOpenApp.STATUS_DISABLED)) {
            throw new BizException("应用状态取值不合法");
        }
        requireApp(id);
        SysOpenApp update = new SysOpenApp();
        update.setId(id);
        update.setStatus(status);
        update.setUpdateTime(LocalDateTime.now());
        appMapper.updateById(update);
    }

    @Transactional
    @Override
    public OpenAppSecretVO resetSecret(Long id) {
        SysOpenApp app = requireApp(id);
        String secret = generateSecret();
        SysOpenApp update = new SysOpenApp();
        update.setId(id);
        update.setAppSecretHash(hash(app.getAppKey(), secret));
        update.setUpdateTime(LocalDateTime.now());
        appMapper.updateById(update);
        return new OpenAppSecretVO(app.getId(), app.getAppKey(), secret);
    }

    @Override
    public SysOpenApp requireApp(Long id) {
        SysOpenApp app = appMapper.selectById(id);
        if (app == null) {
            throw new BizException("开放应用不存在");
        }
        return app;
    }

    @Override
    public SysOpenApp findByKey(String appKey) {
        if (!StringUtils.hasText(appKey)) {
            return null;
        }
        return appMapper.selectOne(new LambdaQueryWrapper<SysOpenApp>()
                .eq(SysOpenApp::getAppKey, appKey)
                .last("limit 1"));
    }

    @Override
    public boolean matchesSecret(SysOpenApp app, String appSecret) {
        if (app == null || !StringUtils.hasText(appSecret)) {
            return false;
        }
        byte[] expected = app.getAppSecretHash() == null
                ? new byte[0]
                : app.getAppSecretHash().getBytes(StandardCharsets.UTF_8);
        byte[] actual = hash(app.getAppKey(), appSecret).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, actual);
    }

    @Transactional
    @Override
    public void touchAccess(SysOpenApp app) {
        if (app == null || app.getId() == null) {
            return;
        }
        SysOpenApp update = new SysOpenApp();
        update.setId(app.getId());
        update.setLastAccessTime(LocalDateTime.now());
        appMapper.updateById(update);
    }

    public static String hash(String appKey, String appSecret) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest((appKey + ":" + appSecret).getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                builder.append(Character.forDigit((b >> 4) & 0xF, 16));
                builder.append(Character.forDigit(b & 0xF, 16));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    private String generateAppKey() {
        for (int i = 0; i < 5; i++) {
            String appKey = "ak" + randomHex(APP_KEY_BYTES);
            if (findByKey(appKey) == null) {
                return appKey;
            }
        }
        throw new BizException("应用标识生成失败，请重试");
    }

    private String generateSecret() {
        return randomHex(APP_SECRET_BYTES);
    }

    private String randomHex(int bytes) {
        byte[] buffer = new byte[bytes];
        RANDOM.nextBytes(buffer);
        StringBuilder builder = new StringBuilder(bytes * 2);
        for (byte b : buffer) {
            builder.append(Character.forDigit((b >> 4) & 0xF, 16));
            builder.append(Character.forDigit(b & 0xF, 16));
        }
        return builder.toString();
    }

    private void requireTenant(Long tenantId) {
        SysTenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw new BizException("绑定租户不存在");
        }
        if (!Integer.valueOf(1).equals(tenant.getStatus())) {
            throw new BizException("绑定租户已停用");
        }
    }

    private Map<Long, String> tenantNames() {
        Map<Long, String> names = new HashMap<>();
        for (SysTenant tenant : TenantContext.platform(() -> tenantMapper.selectList(null))) {
            names.put(tenant.getId(), tenant.getTenantName());
        }
        return names;
    }

    private OpenAppVO toVO(SysOpenApp app, String tenantName, int defaultLimit) {
        OpenAppVO vo = new OpenAppVO();
        vo.setId(app.getId());
        vo.setAppKey(app.getAppKey());
        vo.setAppName(app.getAppName());
        vo.setTenantId(app.getTenantId());
        vo.setTenantName(tenantName);
        vo.setStatus(app.getStatus());
        vo.setRateLimitQps(app.getRateLimitQps());
        vo.setEffectiveRateLimit(app.getRateLimitQps() == null ? defaultLimit : app.getRateLimitQps());
        vo.setRemark(app.getRemark());
        vo.setCreateTime(app.getCreateTime());
        vo.setLastAccessTime(app.getLastAccessTime());
        return vo;
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
