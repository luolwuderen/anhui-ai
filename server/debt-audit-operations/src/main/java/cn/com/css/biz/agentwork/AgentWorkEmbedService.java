package cn.com.css.biz.agentwork;

import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.AgentWorkEmbedSessionVO;
import cn.com.css.system.entity.SysDept;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.entity.SysUser;
import cn.com.css.system.mapper.SysDeptMapper;
import cn.com.css.system.mapper.SysParamMapper;
import cn.com.css.system.mapper.SysUserMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 为当前登录用户签发 AgentWork 工作流应用页的短期嵌入票据。
 *
 * <p>密钥和门户地址支持环境变量覆盖 sys_param，避免把生产密钥长期放在业务表明文里。</p>
 */
@Service
@RequiredArgsConstructor
public class AgentWorkEmbedService {

    private static final Logger log = LoggerFactory.getLogger(AgentWorkEmbedService.class);

    static final String KEY_ENABLED = "agentwork.embed.enabled";
    static final String KEY_BASE_URL = "agentwork.portal.base-url";
    static final String KEY_SECRET = "agentwork.embed.secret";
    static final String KEY_TTL = "agentwork.embed.ticket-ttl-seconds";

    /** 本地同域反代场景：按当前请求的协议与 Host 生成 AgentWork 入口，避免把 host 写死为 localhost。 */
    static final String BASE_REQUEST_ORIGIN = "request-origin";

    static final String ISSUER = "debt-audit";
    static final String AUDIENCE = "agentwork-embed";
    static final int TTL_DEFAULT = 60;
    static final int TTL_MIN = 30;
    static final int TTL_MAX = 300;

    private static final List<String> PARAM_KEYS =
            List.of(KEY_ENABLED, KEY_BASE_URL, KEY_SECRET, KEY_TTL);

    private final SysParamMapper paramMapper;
    private final SysUserMapper userMapper;
    private final SysDeptMapper deptMapper;
    private final Environment environment;

    public AgentWorkEmbedSessionVO createSession(LoginUser loginUser) {
        AgentWorkConfig config = readConfig();
        if (!config.enabled()) {
            return notReady(config.baseUrl(), config.ttlSeconds(), "工作流应用嵌入未启用");
        }
        String configuredBaseUrl = resolveBaseUrl(config.baseUrl());
        if (!StringUtils.hasText(configuredBaseUrl)) {
            return notReady("", config.ttlSeconds(),
                    BASE_REQUEST_ORIGIN.equalsIgnoreCase(config.baseUrl())
                            ? "无法从当前请求识别 AgentWork 同源地址"
                            : "未配置 AgentWork 门户地址");
        }
        if (!StringUtils.hasText(config.secret())) {
            return notReady(configuredBaseUrl, config.ttlSeconds(), "未配置 AgentWork 嵌入票据密钥");
        }

        long now = System.currentTimeMillis() / 1000L;
        String subject = "debt-audit-user-" + loginUser.getUserId();

        Map<String, Object> profile = buildProfile(loginUser);
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("iss", ISSUER);
        claims.put("aud", AUDIENCE);
        claims.put("sub", subject);
        claims.put("jti", UUID.randomUUID().toString().replace("-", ""));
        claims.put("iat", now);
        claims.put("exp", now + config.ttlSeconds());
        claims.put("profile", profile);

        String ticket = EmbedTicketCodec.issue(claims, config.secret());
        String base = normalizeBaseUrl(configuredBaseUrl);
        String embedUrl = base + "/szagent/dashboard?embed=1&ticket="
                + URLEncoder.encode(ticket, StandardCharsets.UTF_8);

        return new AgentWorkEmbedSessionVO(true, embedUrl, base, config.ttlSeconds(), null);
    }

    private AgentWorkEmbedSessionVO notReady(String baseUrl, int ttl, String message) {
        String normalizedBase = StringUtils.hasText(baseUrl) ? normalizeBaseUrl(baseUrl) : "";
        return new AgentWorkEmbedSessionVO(false, "", normalizedBase, ttl, message);
    }

    private Map<String, Object> buildProfile(LoginUser loginUser) {
        String phone = "";
        String deptName = "";
        try {
            SysUser user = userMapper.selectById(loginUser.getUserId());
            if (user != null && StringUtils.hasText(user.getPhone())) {
                phone = user.getPhone().trim();
            }
            if (loginUser.getDeptId() != null) {
                SysDept dept = deptMapper.selectById(loginUser.getDeptId());
                if (dept != null && StringUtils.hasText(dept.getName())) {
                    deptName = dept.getName().trim();
                }
            }
        } catch (RuntimeException e) {
            log.warn("读取嵌入用户资料失败，将仅传递基础信息：{}", e.getMessage());
        }

        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("name", StringUtils.hasText(loginUser.getRealName())
                ? loginUser.getRealName().trim() : loginUser.getUsername());
        profile.put("loginName", loginUser.getUsername());
        profile.put("email", "");
        profile.put("phone", phone);
        profile.put("dept", deptName);
        return profile;
    }

    private AgentWorkConfig readConfig() {
        Map<String, String> dbValues = readParams();
        boolean enabled = boolValue(resolve(KEY_ENABLED, dbValues), false);
        String baseUrl = text(resolve(KEY_BASE_URL, dbValues));
        String secret = text(resolve(KEY_SECRET, dbValues));
        int ttl = clamp(intValue(resolve(KEY_TTL, dbValues), TTL_DEFAULT), TTL_MIN, TTL_MAX);
        return new AgentWorkConfig(enabled, baseUrl, secret, ttl);
    }

    private Map<String, String> readParams() {
        Map<String, String> values = new HashMap<>();
        try {
            List<SysParam> params = paramMapper.selectParams(PARAM_KEYS);
            if (params != null) {
                for (SysParam param : params) {
                    if (param.getParamKey() != null && param.getParamValue() != null) {
                        values.put(param.getParamKey(), param.getParamValue().trim());
                    }
                }
            }
        } catch (RuntimeException e) {
            log.warn("读取 AgentWork 嵌入参数失败，按未配置处理：{}", e.getMessage());
        }
        return values;
    }

    /**
     * 环境变量/配置中心优先。Spring Environment 支持
     * {@code AGENTWORK_EMBED_SECRET} 到 {@code agentwork.embed.secret} 的宽松映射。
     */
    private String resolve(String key, Map<String, String> dbValues) {
        String envValue = environment.getProperty(key);
        if (StringUtils.hasText(envValue)) {
            return envValue.trim();
        }
        return dbValues.get(key);
    }

    private String resolveBaseUrl(String configuredBaseUrl) {
        String value = text(configuredBaseUrl);
        if (!BASE_REQUEST_ORIGIN.equalsIgnoreCase(value)) {
            return value;
        }

        HttpServletRequest request = currentRequest();
        if (request == null) {
            return "";
        }

        String protocol = firstForwardedValue(request.getHeader("X-Forwarded-Proto"));
        if (!StringUtils.hasText(protocol)) {
            protocol = request.getScheme();
        }
        String host = firstForwardedValue(request.getHeader("X-Forwarded-Host"));
        if (!StringUtils.hasText(host)) {
            host = firstForwardedValue(request.getHeader("Host"));
        }
        if (!StringUtils.hasText(host)) {
            host = request.getServerName() + ":" + request.getServerPort();
        }
        return protocol.trim() + "://" + host.trim();
    }

    private static HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }

    private static String firstForwardedValue(String headerValue) {
        if (!StringUtils.hasText(headerValue)) {
            return "";
        }
        int comma = headerValue.indexOf(',');
        return (comma >= 0 ? headerValue.substring(0, comma) : headerValue).trim();
    }

    private static String normalizeBaseUrl(String value) {
        String base = value.trim().replaceAll("/+$", "");
        if (base.endsWith("/szagent")) {
            base = base.substring(0, base.length() - "/szagent".length());
        }
        return base;
    }

    private static String text(String value) {
        return value == null ? "" : value.trim();
    }

    private static boolean boolValue(String value, boolean fallback) {
        if (!StringUtils.hasText(value)) {
            return fallback;
        }
        return "true".equalsIgnoreCase(value.trim()) || "1".equals(value.trim());
    }

    private static int intValue(String value, int fallback) {
        if (!StringUtils.hasText(value)) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.min(max, Math.max(min, value));
    }

    private record AgentWorkConfig(boolean enabled, String baseUrl, String secret, int ttlSeconds) {
    }
}
