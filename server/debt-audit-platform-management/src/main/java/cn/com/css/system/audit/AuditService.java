package cn.com.css.system.audit;

public interface AuditService {

    void record(String module, String action, String target, String result, String detail);
}
