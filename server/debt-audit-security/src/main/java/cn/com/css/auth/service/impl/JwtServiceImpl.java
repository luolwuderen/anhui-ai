package cn.com.css.auth.service.impl;

import cn.com.css.auth.config.JwtProperties;
import cn.com.css.auth.service.JwtService;
import cn.com.css.auth.LoginUser;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;

@Service
public class JwtServiceImpl implements JwtService {

    private final JwtProperties properties;
    private final SecretKey key;

    public JwtServiceImpl(JwtProperties properties) {
        this.properties = properties;
        this.key = Keys.hmacShaKeyFor(properties.getSecret().getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public String generate(LoginUser user) {
        return generate(user, (int) properties.getExpireMinutes());
    }

    @Override
    public String generate(LoginUser user, int expireMinutes) {
        return generate(user, expireMinutes, UUID.randomUUID().toString().replace("-", ""));
    }

    @Override
    public String generate(LoginUser user, int expireMinutes, String tokenId) {
        long now = System.currentTimeMillis();
        long minutes = expireMinutes > 0 ? expireMinutes : properties.getExpireMinutes();
        return Jwts.builder()
                .id(tokenId)
                .subject(String.valueOf(user.getUserId()))
                .claim("username", user.getUsername())
                .claim("realName", user.getRealName())
                .claim("deptId", user.getDeptId())
                .claim("tenantId", user.getTenantId())
                .claim("roles", user.getRoles())
                .claim("perms", user.getPerms())
                .issuedAt(new Date(now))
                .expiration(new Date(now + minutes * 60_000L))
                .signWith(key)
                .compact();
    }

    @Override
    public LoginUser parse(String token) {
        Claims claims = Jwts.parser().verifyWith(key).build()
                .parseSignedClaims(token).getPayload();
        LoginUser user = new LoginUser();
        user.setUserId(Long.valueOf(claims.getSubject()));
        user.setUsername(claims.get("username", String.class));
        user.setRealName(claims.get("realName", String.class));
        user.setTokenId(claims.getId());
        Object deptId = claims.get("deptId");
        if (deptId != null) {
            user.setDeptId(Long.valueOf(String.valueOf(deptId)));
        }
        Object tenantId = claims.get("tenantId");
        if (tenantId != null) {
            user.setTenantId(Long.valueOf(String.valueOf(tenantId)));
        }
        Object roles = claims.get("roles");
        List<String> list = new ArrayList<>();
        if (roles instanceof List<?> raw) {
            for (Object o : raw) {
                list.add(String.valueOf(o));
            }
        }
        user.setRoles(list);
        user.setPerms(toStringList(claims.get("perms")));
        return user;
    }

    private List<String> toStringList(Object value) {
        List<String> list = new ArrayList<>();
        if (value instanceof List<?> raw) {
            for (Object o : raw) {
                list.add(String.valueOf(o));
            }
        }
        return list;
    }
}
