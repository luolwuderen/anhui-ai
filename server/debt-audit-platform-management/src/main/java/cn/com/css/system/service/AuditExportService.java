package cn.com.css.system.service;

import cn.com.css.system.dto.AuditExportVO;
import cn.com.css.system.dto.AuditInsightQuery;

import java.time.LocalDate;
import java.util.List;

/**
 * 审计日志导出记录：每次导出落一条记录，页面可按记录核对条件并重新导出。
 */
public interface AuditExportService {

    public static final String SCOPE_ALL = "ALL";

    public static final String SCOPE_FAIL = "FAIL";

    public static final String SCOPE_NIGHT = "NIGHT";

    void record(AuditInsightQuery query, String scope, LocalDate startDay, LocalDate endDay,
        long rowCount, String fileName);

    List<AuditExportVO> recent();

    /**
     * 范围名称：仅接受全部、仅失败、仅非工作时间三种，其余由调用方拒绝。
     */
    static String scopeLabel(String scope) {
        if (SCOPE_FAIL.equals(scope)) {
            return "仅失败";
        }
        if (SCOPE_NIGHT.equals(scope)) {
            return "仅非工作时间";
        }
        return "全部";
    }
}
