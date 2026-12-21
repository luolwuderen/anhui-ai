package cn.com.css.system.audit.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.entity.SysAuditLog;
import cn.com.css.system.mapper.SysAuditLogMapper;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditServiceImpl implements AuditService {

    private final SysAuditLogMapper auditLogMapper;

    @Override
    public void record(String module, String action, String target, String result, String detail) {
        try {
            SysAuditLog last = auditLogMapper.selectOne(
                    new QueryWrapper<SysAuditLog>().orderByDesc("id").last("limit 1"));
            String prevHash = last == null ? "GENESIS" : last.getHash();

            LoginUser user = null;
            try {
                user = CurrentUserHolder.get();
            } catch (Exception ignored) {
                // 未认证场景（如登录失败）不记录用户
            }
            String username = user == null ? "anonymous" : user.getUsername();
            LocalDateTime now = LocalDateTime.now();
            String payload = String.join("|", username, module, action, target, result, detail, now.toString());
            String hash = sha256(prevHash + payload);

            SysAuditLog entity = new SysAuditLog();
            entity.setUserId(user == null ? null : user.getUserId());
            entity.setUsername(username);
            entity.setModule(module);
            entity.setAction(action);
            entity.setTarget(target);
            entity.setResult(result);
            entity.setDetail(detail);
            entity.setIp(clientIp());
            entity.setPrevHash(prevHash);
            entity.setHash(hash);
            entity.setCreateTime(now);
            auditLogMapper.insert(entity);
        } catch (Exception e) {
            log.warn("审计日志写入失败: {}", e.getMessage());
        }
    }

    private String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return String.valueOf(text.hashCode());
        }
    }

    private String clientIp() {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            return "";
        }
        HttpServletRequest request = attrs.getRequest();
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
