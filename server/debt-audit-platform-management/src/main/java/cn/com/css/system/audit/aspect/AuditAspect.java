package cn.com.css.system.audit.aspect;

import cn.com.css.system.audit.AuditService;
import cn.com.css.system.audit.annotation.AuditLog;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

@Aspect
@Component
@RequiredArgsConstructor
public class AuditAspect {

    private final AuditService auditService;

    @Around("@annotation(auditLog)")
    public Object around(ProceedingJoinPoint point, AuditLog auditLog) throws Throwable {
        String target = point.getSignature().getDeclaringType().getSimpleName() + "." + point.getSignature().getName();
        try {
            Object result = point.proceed();
            auditService.record(auditLog.module(), auditLog.action(), target, "SUCCESS", "执行成功");
            return result;
        } catch (Throwable e) {
            auditService.record(auditLog.module(), auditLog.action(), target, "FAIL", e.getMessage());
            throw e;
        }
    }
}
