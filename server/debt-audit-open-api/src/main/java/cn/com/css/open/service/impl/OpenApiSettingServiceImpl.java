package cn.com.css.open.service.impl;

import cn.com.css.open.service.OpenApiSettingService;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link OpenApiSettingService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class OpenApiSettingServiceImpl implements OpenApiSettingService {

    private static final Logger log = LoggerFactory.getLogger(OpenApiSettingService.class);




    private static final List<String> KEYS = List.of(
            KEY_TOKEN_EXPIRE_MINUTES, KEY_RATE_LIMIT_DEFAULT, KEY_RATE_LIMIT_WINDOW, KEY_LOG_RETENTION_DAYS);

    private final SysParamMapper paramMapper;

    @Override
    public OpenApiSettings current() {
        Map<String, String> values = readAll();
        return new OpenApiSettings(
                clamp(intValue(values.get(KEY_TOKEN_EXPIRE_MINUTES), DEFAULT_TOKEN_EXPIRE_MINUTES),
                        TOKEN_EXPIRE_MIN, TOKEN_EXPIRE_MAX),
                clamp(intValue(values.get(KEY_RATE_LIMIT_DEFAULT), DEFAULT_RATE_LIMIT),
                        RATE_LIMIT_MIN, RATE_LIMIT_MAX),
                clamp(intValue(values.get(KEY_RATE_LIMIT_WINDOW), DEFAULT_RATE_LIMIT_WINDOW_SECONDS),
                        RATE_WINDOW_MIN, RATE_WINDOW_MAX),
                clamp(intValue(values.get(KEY_LOG_RETENTION_DAYS), DEFAULT_LOG_RETENTION_DAYS),
                        LOG_RETENTION_MIN, LOG_RETENTION_MAX));
    }

    private Map<String, String> readAll() {
        Map<String, String> values = new HashMap<>();
        List<SysParam> params = paramMapper.selectParams(KEYS);
        if (params != null) {
            for (SysParam param : params) {
                if (param.getParamKey() != null && param.getParamValue() != null) {
                    values.put(param.getParamKey(), param.getParamValue().trim());
                }
            }
        }
        return values;
    }

    private int intValue(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            log.warn("开放接口参数值非法，回落默认值：raw={}，默认={}", raw, fallback);
            return fallback;
        }
    }

    private int clamp(int value, int min, int max) {
        return Math.min(Math.max(value, min), max);
    }

}
