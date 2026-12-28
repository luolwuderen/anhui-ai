package cn.com.css.biz.workflow.node;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * HTTP 节点目标地址白名单与基础 SSRF 防护。
 *
 * <p>白名单取自 {@code workflow.http.allowed-hosts}（sys_param，WORKFLOW 分类）：
 * 为空时默认拒绝所有请求；名单支持精确主机/IP 与域名后缀。云元数据地址等高危目标始终拦截。
 */
@Component
public class WorkflowHttpTargetValidator {

    public static final String ALLOWED_HOSTS_KEY = "workflow.http.allowed-hosts";

    private static final Logger log = LoggerFactory.getLogger(WorkflowHttpTargetValidator.class);
    private static final InetAddress METADATA_V4 = loopbackLiteral("169.254.169.254");
    private static final InetAddress METADATA_V6 = loopbackLiteral("fd00:ec2::254");

    private final SysParamMapper paramMapper;

    public WorkflowHttpTargetValidator(SysParamMapper paramMapper) {
        this.paramMapper = paramMapper;
    }

    /** 校验 URL 并返回解析后的 URI；非法目标直接抛出业务异常。 */
    public URI validate(String rawUrl) {
        if (!StringUtils.hasText(rawUrl)) {
            throw new BizException("HTTP 节点未配置请求地址（url）");
        }
        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException e) {
            throw new BizException("HTTP 节点请求地址不是合法 URL：" + rawUrl);
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new BizException("HTTP 节点仅支持 http/https 地址：" + rawUrl);
        }
        String host = uri.getHost();
        if (!StringUtils.hasText(host)) {
            throw new BizException("HTTP 节点请求地址缺少主机名：" + rawUrl);
        }
        if (uri.getUserInfo() != null) {
            throw new BizException("HTTP 节点不允许在 URL 中携带账号密码，请改用请求头配置认证信息");
        }

        String normalizedHost = host.toLowerCase(Locale.ROOT).replace("[", "").replace("]", "");
        List<String> allowedHosts = allowedHosts();
        if (allowedHosts.isEmpty()) {
            throw new BizException("HTTP 节点目标主机白名单为空，请管理员在参数配置中设置 "
                    + ALLOWED_HOSTS_KEY + "（精确主机或 .example.com 域名后缀）后再执行");
        }
        if (!matchesAllowedHost(normalizedHost, allowedHosts)) {
            throw new BizException("HTTP 节点目标主机不在白名单内：" + host
                    + "；请管理员在参数 " + ALLOWED_HOSTS_KEY + " 中加入该主机或域名后缀");
        }

        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(host);
        } catch (UnknownHostException e) {
            throw new BizException("HTTP 节点目标域名解析失败：" + host);
        }
        for (InetAddress address : addresses) {
            if (isAlwaysBlocked(address)) {
                throw new BizException("HTTP 节点禁止访问云元数据、通配或组播地址："
                        + address.getHostAddress());
            }
        }
        return uri;
    }

    private List<String> allowedHosts() {
        String raw = null;
        try {
            List<SysParam> params = paramMapper.selectParams(List.of(ALLOWED_HOSTS_KEY));
            if (params != null) {
                for (SysParam param : params) {
                    if (ALLOWED_HOSTS_KEY.equals(param.getParamKey())) {
                        raw = param.getParamValue();
                        break;
                    }
                }
            }
        } catch (RuntimeException e) {
            log.warn("读取 HTTP 节点白名单参数失败，按空白名单处理：{}", e.getMessage());
            return List.of();
        }
        if (!StringUtils.hasText(raw)) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (String token : raw.split("[,，;；\\s]+")) {
            String rule = normalizeRule(token);
            if (!rule.isEmpty()) {
                result.add(rule);
            }
        }
        return result;
    }

    private static String normalizeRule(String token) {
        if (!StringUtils.hasText(token)) {
            return "";
        }
        String value = token.trim().toLowerCase(Locale.ROOT);
        if (value.contains("://")) {
            try {
                URI uri = URI.create(value);
                value = uri.getHost() == null ? value : uri.getHost();
            } catch (IllegalArgumentException ignored) {
                // 保留原始 token，后续匹配失败时由配置人员修正
            }
        }
        if (value.startsWith("[")) {
            int end = value.indexOf(']');
            value = end > 1 ? value.substring(1, end) : value.replace("[", "").replace("]", "");
        } else if (value.chars().filter(ch -> ch == ':').count() == 1) {
            // 去掉 host:port 中的端口；多个冒号时按裸 IPv6 字面量处理。
            value = value.substring(0, value.indexOf(':'));
        }
        if (value.startsWith(".")) {
            value = value.substring(1);
        }
        return value.replaceAll("/+$", "");
    }

    static boolean matchesAllowedHost(String host, List<String> allowedHosts) {
        for (String rule : allowedHosts) {
            if (host.equals(rule) || host.endsWith("." + rule)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isAlwaysBlocked(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isMulticastAddress()) {
            return true;
        }
        byte[] actual = address.getAddress();
        return address.equals(METADATA_V4) || address.equals(METADATA_V6)
                || (actual.length == 4
                && (actual[0] & 0xFF) == 169
                && (actual[1] & 0xFF) == 254
                && (actual[2] & 0xFF) == 169
                && (actual[3] & 0xFF) == 254);
    }

    private static InetAddress loopbackLiteral(String literal) {
        try {
            return InetAddress.getByName(literal);
        } catch (UnknownHostException e) {
            throw new ExceptionInInitializerError(e);
        }
    }
}
