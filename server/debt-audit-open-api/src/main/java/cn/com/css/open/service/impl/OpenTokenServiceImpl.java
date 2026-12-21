package cn.com.css.open.service.impl;

import cn.com.css.auth.config.JwtProperties;
import cn.com.css.open.service.OpenApiSettingService;
import cn.com.css.open.service.OpenTokenService;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import javax.crypto.SecretKey;

/**
 * {@link OpenTokenService} 的默认实现。
 */
@Service
public class OpenTokenServiceImpl implements OpenTokenService {

    private static final String CLAIM_TYPE = "typ";
    private static final String CLAIM_TENANT = "tenantId";

    private final SecretKey key;
    private final OpenApiSettingService settingService;

    public OpenTokenServiceImpl(JwtProperties properties, OpenApiSettingService settingService) {
        this.key = Keys.hmacShaKeyFor(properties.getSecret().getBytes(StandardCharsets.UTF_8));
        this.settingService = settingService;
    }

    @Override
    public IssuedToken issue(String appKey, long tenantId) {
        int minutes = settingService.current().tokenExpireMinutes();
        long now = System.currentTimeMillis();
        String token = Jwts.builder()
                .subject(appKey)
                .claim(CLAIM_TYPE, TOKEN_TYPE)
                .claim(CLAIM_TENANT, tenantId)
                .issuedAt(new Date(now))
                .expiration(new Date(now + minutes * 60_000L))
                .signWith(key)
                .compact();
        return new IssuedToken(token, minutes * 60L);
    }

    @Override
    public OpenToken parse(String token) {
        try {
            Claims claims = Jwts.parser().verifyWith(key).build()
                    .parseSignedClaims(token).getPayload();
            if (!TOKEN_TYPE.equals(claims.get(CLAIM_TYPE, String.class))) {
                throw new InvalidTokenException("令牌类型不匹配");
            }
            String appKey = claims.getSubject();
            Object tenantId = claims.get(CLAIM_TENANT);
            if (appKey == null || tenantId == null) {
                throw new InvalidTokenException("令牌缺少应用或租户信息");
            }
            return new OpenToken(appKey, Long.valueOf(String.valueOf(tenantId)));
        } catch (InvalidTokenException e) {
            throw e;
        } catch (Exception e) {
            throw new InvalidTokenException("令牌无效或已过期");
        }
    }



}
