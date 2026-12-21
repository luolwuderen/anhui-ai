package cn.com.css.system.service;

import cn.com.css.system.dto.AuditDisposalSaveRequest;
import cn.com.css.system.dto.AuditDisposalSlaVO;
import cn.com.css.system.dto.AuditDisposalVO;

import java.util.List;

/**
 * 审计对象核查处置：对风险画像中的对象登记处置状态与说明，同一对象只保留一条记录，
 * 重复登记即覆盖状态与说明；登记与撤销均写入审计留痕。
 */
public interface AuditDisposalService {

    public static final String STATUS_FOLLOW_UP = "FOLLOW_UP";

    public static final String STATUS_CONFIRMED = "CONFIRMED";

    public static final String STATUS_FALSE_POSITIVE = "FALSE_POSITIVE";

    List<AuditDisposalVO> list(String status, String keyword);

    AuditDisposalVO save(AuditDisposalSaveRequest request);

    void remove(Long id);

    /**
     * 处置时效看板：按状态统计闭环率与超期待跟进，并按处理人聚合平均闭环时长。
     * 只读聚合，不写审计留痕；闭环指「已核查」或「误报」，待跟进超过 slaHours 小时计入超时。
     */
    AuditDisposalSlaVO sla(Integer slaHours);

    /**
     * 状态名称：未登记按「未处置」展示，未知状态原样返回便于排查历史数据。
     */
    static String statusLabel(String status) {
        if (STATUS_CONFIRMED.equals(status)) {
            return "已核查";
        }
        if (STATUS_FALSE_POSITIVE.equals(status)) {
            return "误报";
        }
        if (STATUS_FOLLOW_UP.equals(status)) {
            return "待跟进";
        }
        return status == null ? "未处置" : status;
    }

    static boolean validStatus(String status) {
        return STATUS_FOLLOW_UP.equals(status) || STATUS_CONFIRMED.equals(status)
                || STATUS_FALSE_POSITIVE.equals(status);
    }
}
