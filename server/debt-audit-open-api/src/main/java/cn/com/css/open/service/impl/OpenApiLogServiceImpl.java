package cn.com.css.open.service.impl;

import cn.com.css.open.entity.SysOpenApiLog;
import cn.com.css.open.mapper.SysOpenApiLogMapper;
import cn.com.css.open.service.OpenApiLogService;
import cn.com.css.open.service.OpenApiSettingService;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicLong;

/**
 * {@link OpenApiLogService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class OpenApiLogServiceImpl implements OpenApiLogService {

    private static final Logger log = LoggerFactory.getLogger(OpenApiLogService.class);
    private static final long CLEAN_INTERVAL_MS = 3_600_000L;

    private final SysOpenApiLogMapper logMapper;
    private final OpenApiSettingService settingService;

    private final AtomicLong nextCleanAt = new AtomicLong();

    @Override
    public void record(String appKey, Long tenantId, String method, String path, int status,
                       long durationMs, String ip) {
        try {
            SysOpenApiLog row = new SysOpenApiLog();
            row.setAppKey(appKey == null ? "-" : appKey);
            row.setTenantId(tenantId == null ? 1L : tenantId);
            row.setMethod(method);
            row.setPath(path == null ? "" : path.substring(0, Math.min(path.length(), 255)));
            row.setStatus(status);
            row.setDurationMs((int) Math.min(durationMs, Integer.MAX_VALUE));
            row.setIp(ip == null ? null : ip.substring(0, Math.min(ip.length(), 64)));
            row.setCreateTime(LocalDateTime.now());
            logMapper.insert(row);
        } catch (Exception e) {
            log.warn("开放接口调用日志写入失败：appKey={}，path={}，原因={}", appKey, path, e.getMessage());
        }
    }

    @Override
    public void cleanExpired() {
        long now = System.currentTimeMillis();
        long next = nextCleanAt.get();
        if (now < next) {
            return;
        }
        if (!nextCleanAt.compareAndSet(next, now + CLEAN_INTERVAL_MS)) {
            return;
        }
        try {
            int days = settingService.current().logRetentionDays();
            int removed = logMapper.deleteBefore(LocalDateTime.now().minusDays(days));
            if (removed > 0) {
                log.info("开放接口调用日志清理完成：保留 {} 天，删除 {} 条", days, removed);
            }
        } catch (Exception e) {
            log.warn("开放接口调用日志清理失败：{}", e.getMessage());
        }
    }
}
