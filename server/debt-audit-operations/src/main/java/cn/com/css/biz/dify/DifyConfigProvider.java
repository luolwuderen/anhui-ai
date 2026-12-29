package cn.com.css.biz.dify;

import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dify 运行时配置读取：每次调用实时读取 sys_param，参数页修改后立即生效。
 * 缺失或非法值回落默认，不抛出异常，避免参数配置错误阻断工作流页面。
 */
@Component
@RequiredArgsConstructor
public class DifyConfigProvider {

    private static final Logger log = LoggerFactory.getLogger(DifyConfigProvider.class);

    static final String KEY_ENABLED = "dify.enabled";
    static final String KEY_CONSOLE_URL = "dify.console.base-url";
    static final String KEY_API_URL = "dify.api.base-url";
    static final String KEY_APP_ID = "dify.app.id";
    static final String KEY_API_KEY = "dify.api.key";
    static final String KEY_USER = "dify.user";
    static final String KEY_TIMEOUT = "dify.timeout.seconds";
    static final String KEY_PROXY_ENABLED = "dify.proxy.enabled";
    static final String KEY_PROXY_TARGET = "dify.proxy.target";
    static final String KEY_PROXY_STRIP_PREFIX = "dify.proxy.strip-prefix";
    static final String KEY_TOOL_TOKEN = "dify.tool.token";
    static final String KEY_TOOL_TOKEN_PREVIOUS = "dify.tool.token.previous";
    static final String KEY_TOOL_WRITE_ENABLED = "dify.tool.write.enabled";
    static final String KEY_TOOL_OPERATOR = "dify.tool.operator";
    static final String KEY_CONSOLE_USERNAME = "dify.console.username";
    static final String KEY_CONSOLE_PASSWORD = "dify.console.password";

    private static final int TIMEOUT_MIN = 5;
    private static final int TIMEOUT_MAX = 600;
    private static final int TIMEOUT_DEFAULT = 120;

    private static final List<String> KEYS = List.of(
            KEY_ENABLED, KEY_CONSOLE_URL, KEY_API_URL, KEY_APP_ID, KEY_API_KEY, KEY_USER, KEY_TIMEOUT,
            KEY_PROXY_ENABLED, KEY_PROXY_TARGET, KEY_PROXY_STRIP_PREFIX, KEY_TOOL_TOKEN,
            KEY_TOOL_TOKEN_PREVIOUS, KEY_TOOL_WRITE_ENABLED, KEY_TOOL_OPERATOR,
            KEY_CONSOLE_USERNAME, KEY_CONSOLE_PASSWORD);

    private final SysParamMapper paramMapper;
    private final Environment environment;

    public DifyConfig current() {
        Map<String, String> values = readAll();
        return new DifyConfig(
                boolValue(resolve(KEY_ENABLED, values), false),
                text(resolve(KEY_CONSOLE_URL, values)),
                text(resolve(KEY_API_URL, values)),
                text(resolve(KEY_APP_ID, values)),
                text(resolve(KEY_API_KEY, values)),
                text(resolve(KEY_USER, values)).isEmpty() ? "debt-audit" : text(resolve(KEY_USER, values)),
                clamp(intValue(resolve(KEY_TIMEOUT, values), TIMEOUT_DEFAULT), TIMEOUT_MIN, TIMEOUT_MAX),
                boolValue(resolve(KEY_PROXY_ENABLED, values), false),
                text(resolve(KEY_PROXY_TARGET, values)),
                boolValue(resolve(KEY_PROXY_STRIP_PREFIX, values), false),
                text(resolve(KEY_TOOL_TOKEN, values)),
                text(resolve(KEY_TOOL_TOKEN_PREVIOUS, values)),
                boolValue(resolve(KEY_TOOL_WRITE_ENABLED, values), false),
                text(resolve(KEY_TOOL_OPERATOR, values)));
    }

    /** 接口回传用：密钥只回传是否已配置，不返回明文。 */
    public boolean apiKeyConfigured() {
        return !current().apiKey().isEmpty();
    }

    /**
     * 控制台账号：同源代理用它自动登录 Dify，实现「登录本系统即可用编排页」。
     * 只给会话组件内部使用，不进入配置视图，不写日志。
     */
    public ConsoleCredential consoleCredential() {
        Map<String, String> values = readAll();
        return new ConsoleCredential(text(resolve(KEY_CONSOLE_USERNAME, values)),
                text(resolve(KEY_CONSOLE_PASSWORD, values)));
    }

    /**
     * 部署环境变量/配置中心优先级高于 sys_param：
     * 例如 DIFY_TOOL_TOKEN 可覆盖 dify.tool.token，便于通过 K8s Secret 注入密钥。
     */
    private String resolve(String key, Map<String, String> dbValues) {
        String envValue = environment.getProperty(key);
        if (StringUtils.hasText(envValue)) {
            return envValue.trim();
        }
        return dbValues.get(key);
    }

    /** 控制台账号口令对：两个都填才视为已配置。 */
    public record ConsoleCredential(String username, String password) {
        public boolean configured() {
            return username != null && !username.isBlank() && password != null && !password.isBlank();
        }
    }

    private Map<String, String> readAll() {
        Map<String, String> values = new HashMap<>();
        try {
            List<SysParam> params = paramMapper.selectParams(KEYS);
            if (params != null) {
                for (SysParam param : params) {
                    if (param.getParamKey() != null && param.getParamValue() != null) {
                        values.put(param.getParamKey(), param.getParamValue().trim());
                    }
                }
            }
        } catch (RuntimeException e) {
            log.warn("读取 Dify 参数失败，按未配置处理：{}", e.getMessage());
        }
        return values;
    }

    private static String text(String value) {
        return value == null ? "" : value.trim();
    }

    private static boolean boolValue(String value, boolean fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return "true".equalsIgnoreCase(value.trim()) || "1".equals(value.trim());
    }

    private static int intValue(String value, int fallback) {
        if (value == null || value.isBlank()) {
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
}
