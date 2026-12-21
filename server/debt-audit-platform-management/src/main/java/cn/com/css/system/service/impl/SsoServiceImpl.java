package cn.com.css.system.service.impl;

import cn.com.css.common.crypto.Sm3Util;
import cn.com.css.common.crypto.Sm4Util;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.dto.SsoAuthorizeVO;
import cn.com.css.system.dto.SsoTicketVO;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.entity.SysSsoTicket;
import cn.com.css.system.entity.SysUser;
import cn.com.css.system.mapper.SysParamMapper;
import cn.com.css.system.mapper.SysSsoTicketMapper;
import cn.com.css.system.mapper.SysUserMapper;
import cn.com.css.system.audit.component.SsoOAuth2Client;
import cn.com.css.system.service.SsoService;
import cn.com.css.system.audit.component.SsoTicketVerifier;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * {@link SsoService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class SsoServiceImpl implements SsoService {

    private static final String DEFAULT_CALLBACK = "/sso/callback";

    private final SysSsoTicketMapper ticketMapper;
    private final SysParamMapper paramMapper;
    private final SysUserMapper userMapper;
    private final AuditService auditService;
    private final SsoTicketVerifier ticketVerifier;
    private final SsoOAuth2Client oauth2Client;

    private static final long STATE_TTL_MILLIS = 300_000L;

    @Value("${app.security.sm4-key:0123456789abcdeffedcba9876543210}")
    private String sm4Key;

    @Value("${app.security.sm4-iv:000102030405060708090a0b0c0d0e0f}")
    private String sm4Iv;

    @Value("${app.security.sign-secret:debt-audit-ai-sign-2026}")
    private String signSecret;

    /** 生产环境建议通过环境变量注入 client_secret，避免明文存库 */
    @Value("${app.sso.client-secret:}")
    private String clientSecretOverride;

    @Override
    public SsoAuthorizeVO authorize() {
        SsoAuthorizeVO vo = new SsoAuthorizeVO();
        String mode = param("sso.mode", "REDIRECT");
        if ("MOCK".equalsIgnoreCase(mode)) {
            vo.setMode("MOCK");
        } else if (oauth2Enabled()) {
            vo.setMode("OAUTH2");
        } else {
            vo.setMode("REDIRECT");
        }
        String callback = callbackUrl();
        vo.setCallbackUrl(callback);
        vo.setMockUsername(param("sso.mock-username", "admin"));
        if ("OAUTH2".equals(vo.getMode())) {
            vo.setAuthorizeUrl(oauth2AuthorizeUrl(callback));
        } else if ("REDIRECT".equals(vo.getMode())) {
            String authorizeUrl = param("sso.authorize-url", "");
            if (!authorizeUrl.isBlank()) {
                String appId = param("sso.app-id", "debt-audit-ai");
                vo.setAuthorizeUrl(authorizeUrl + (authorizeUrl.contains("?") ? "&" : "?")
                        + "appId=" + encode(appId) + "&redirect=" + encode(callback));
            }
        }
        return vo;
    }

    @Override
    public boolean mockEnabled() {
        return "MOCK".equalsIgnoreCase(param("sso.mode", "REDIRECT"));
    }

    @Override
    public boolean oauth2Enabled() {
        return "OAUTH2".equalsIgnoreCase(param("sso.mode", "REDIRECT"));
    }

    @Override
    public SsoTicketVO issueMockTicket(String username) {
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username)
                .last("limit 1"));
        if (user == null) {
            throw new BizException("统一身份认证账号未在本系统建立映射");
        }
        int ttl = parseInt(param("sso.ticket-ttl-seconds", "120"), 120);
        String ticket = "ST-" + UUID.randomUUID().toString().replace("-", "");
        String plain = username + "|" + System.currentTimeMillis() + "|"
                + UUID.randomUUID().toString().replace("-", "");
        String payload = Sm4Util.encryptCbcHex(sm4Key, sm4Iv, plain);
        SysSsoTicket entity = new SysSsoTicket();
        entity.setTicket(ticket);
        entity.setPayload(payload);
        entity.setSignature(Sm3Util.hmacHex(signSecret, ticket + "|" + payload));
        entity.setExpireTime(LocalDateTime.now().plusSeconds(ttl));
        entity.setUsed(0);
        entity.setCreateTime(LocalDateTime.now());
        ticketMapper.insert(entity);
        auditService.record("统一身份认证", "签发票据", ticket, "SUCCESS", "演示模式签发，有效期 " + ttl + " 秒");
        return new SsoTicketVO(ticket, ttl);
    }

    @Override
    public String exchange(String ticket) {
        if (mockEnabled()) {
            return exchangeMock(ticket);
        }
        if (oauth2Enabled()) {
            reject(ticket, "当前为 OAuth2 授权码模式，不支持票据回调");
        }
        return exchangeRedirect(ticket);
    }

    @Override
    public String exchangeOAuth2(String code, String state) {
        if (!oauth2Enabled()) {
            throw new BizException("统一身份认证未启用 OAuth2 授权码模式");
        }
        if (code == null || code.isBlank()) {
            reject("code=", "授权码为空");
        }
        try {
            verifyState(state);
        } catch (BizException e) {
            auditService.record("统一身份认证", "授权码登录", "state=" + state, "FAIL", e.getMessage());
            throw e;
        }
        String redirectUri = callbackUrl();
        String username = oauth2Client.exchange(new SsoOAuth2Client.OAuth2Context(
                param("sso.oauth2.token-url", ""),
                param("sso.oauth2.client-id", ""),
                clientSecret(),
                param("sso.oauth2.client-auth", "POST"),
                code,
                redirectUri,
                param("sso.oauth2.userinfo-url", ""),
                param("sso.oauth2.username-field", "preferred_username"),
                parseInt(param("sso.verify-timeout-ms", "5000"), 5000)));
        auditService.record("统一身份认证", "授权码登录", code, "SUCCESS", "统一身份认证平台授权码校验通过");
        return username;
    }

    public String buildState() {
        String raw = System.currentTimeMillis() + "." + UUID.randomUUID().toString().replace("-", "");
        return raw + "." + Sm3Util.hmacHex(signSecret, raw);
    }

    void verifyState(String state) {
        if (state == null || state.isBlank()) {
            throw new BizException("统一身份认证请求缺少校验参数，请重新发起登录");
        }
        String[] parts = state.split("\\.");
        if (parts.length != 3) {
            throw new BizException("统一身份认证校验参数无效，请重新发起登录");
        }
        String raw = parts[0] + "." + parts[1];
        if (!Sm3Util.hmacHex(signSecret, raw).equals(parts[2])) {
            throw new BizException("统一身份认证校验参数被篡改，请重新发起登录");
        }
        long issuedAt;
        try {
            issuedAt = Long.parseLong(parts[0]);
        } catch (NumberFormatException e) {
            throw new BizException("统一身份认证校验参数无效，请重新发起登录");
        }
        if (System.currentTimeMillis() - issuedAt > STATE_TTL_MILLIS) {
            throw new BizException("统一身份认证会话已过期，请重新发起登录");
        }
    }

    private String callbackUrl() {
        String configured = param("sso.callback-url", DEFAULT_CALLBACK);
        return configured == null ? DEFAULT_CALLBACK : configured;
    }

    private String oauth2AuthorizeUrl(String callback) {
        String authorizeUrl = param("sso.oauth2.authorize-url", "");
        if (authorizeUrl.isBlank()) {
            return "";
        }
        StringBuilder url = new StringBuilder(authorizeUrl)
                .append(authorizeUrl.contains("?") ? "&" : "?")
                .append("response_type=code")
                .append("&client_id=").append(encode(param("sso.oauth2.client-id", "")))
                .append("&redirect_uri=").append(encode(callback))
                .append("&state=").append(encode(buildState()));
        String scope = param("sso.oauth2.scope", "openid profile");
        if (!scope.isBlank()) {
            url.append("&scope=").append(encode(scope));
        }
        return url.toString();
    }

    private String clientSecret() {
        String override = clientSecretOverride;
        if (override != null && !override.isBlank()) {
            return override;
        }
        return param("sso.oauth2.client-secret", "");
    }

    /**
     * 生产模式：回调票据交由统一身份认证平台校验接口核验，并在本地登记核销防重放。
     */
    private String exchangeRedirect(String ticket) {
        String verifyUrl = param("sso.verify-url", "");
        if (verifyUrl.isBlank()) {
            reject(ticket, "统一身份认证未配置票据校验接口，请联系管理员");
        }
        SysSsoTicket record = ticketMapper.selectOne(new LambdaQueryWrapper<SysSsoTicket>()
                .eq(SysSsoTicket::getTicket, ticket)
                .last("limit 1"));
        if (record != null && Integer.valueOf(1).equals(record.getUsed())) {
            reject(ticket, "票据已被使用");
        }
        int ttl = parseInt(param("sso.ticket-ttl-seconds", "120"), 120);
        if (record == null) {
            record = new SysSsoTicket();
            record.setTicket(ticket);
            record.setPayload("REDIRECT");
            record.setSignature("-");
            record.setExpireTime(LocalDateTime.now().plusSeconds(ttl));
            record.setUsed(0);
            record.setCreateTime(LocalDateTime.now());
            try {
                ticketMapper.insert(record);
            } catch (DuplicateKeyException e) {
                reject(ticket, "票据已被使用");
            }
        } else if (record.getExpireTime() == null || record.getExpireTime().isBefore(LocalDateTime.now())) {
            reject(ticket, "票据已过期");
        }
        String username = ticketVerifier.verify(
                verifyUrl,
                param("sso.app-id", "debt-audit-ai"),
                ticket,
                param("sso.verify-username-field", "username"),
                parseInt(param("sso.verify-timeout-ms", "5000"), 5000));
        int updated = ticketMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<SysSsoTicket>()
                .eq("id", record.getId())
                .eq("used", 0)
                .set("used", 1)
                .set("used_time", LocalDateTime.now()));
        if (updated == 0) {
            reject(ticket, "票据已被使用");
        }
        auditService.record("统一身份认证", "票据核销", ticket, "SUCCESS", "统一身份认证平台校验通过并完成核销");
        return username;
    }

    private String exchangeMock(String ticket) {
        SysSsoTicket entity = ticketMapper.selectOne(new LambdaQueryWrapper<SysSsoTicket>()
                .eq(SysSsoTicket::getTicket, ticket)
                .last("limit 1"));
        if (entity == null) {
            reject(ticket, "票据无效");
        }
        if (Integer.valueOf(1).equals(entity.getUsed())) {
            reject(ticket, "票据已被使用");
        }
        if (entity.getExpireTime() == null || entity.getExpireTime().isBefore(LocalDateTime.now())) {
            reject(ticket, "票据已过期");
        }
        String expected = Sm3Util.hmacHex(signSecret, ticket + "|" + entity.getPayload());
        if (!expected.equals(entity.getSignature())) {
            reject(ticket, "票据签名校验失败");
        }
        int updated = ticketMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<SysSsoTicket>()
                .eq("id", entity.getId())
                .eq("used", 0)
                .set("used", 1)
                .set("used_time", LocalDateTime.now()));
        if (updated == 0) {
            reject(ticket, "票据已被使用");
        }
        String plain = Sm4Util.decryptCbcHex(sm4Key, sm4Iv, entity.getPayload());
        String username = plain.split("\\|")[0];
        auditService.record("统一身份认证", "票据核销", ticket, "SUCCESS", "票据校验通过并完成核销");
        return username;
    }

    private void reject(String ticket, String reason) {
        auditService.record("统一身份认证", "票据校验", ticket, "FAIL", reason);
        throw new BizException(reason);
    }

    public String param(String key, String defaultValue) {
        SysParam param = paramMapper.selectOne(new LambdaQueryWrapper<SysParam>()
                .eq(SysParam::getParamKey, key)
                .last("limit 1"));
        if (param == null || param.getParamValue() == null || param.getParamValue().isBlank()) {
            return defaultValue;
        }
        return param.getParamValue();
    }

    private int parseInt(String value, int defaultValue) {
        try {
            return Integer.parseInt(value);
        } catch (Exception e) {
            return defaultValue;
        }
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
