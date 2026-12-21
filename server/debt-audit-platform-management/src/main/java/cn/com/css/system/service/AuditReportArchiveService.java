package cn.com.css.system.service;

import cn.com.css.system.dto.AuditAnalysisVO;
import cn.com.css.system.dto.AuditReportArchiveVO;
import cn.com.css.system.dto.AuditReportDetailVO;
import cn.com.css.system.entity.SysAuditReport;

import java.time.LocalDate;
import java.util.List;

/**
 * 审计摘要报告归档：摘要生成即落库保存完整 HTML，可按最近记录回看并再次下载。
 * 归档写入不额外产生审计留痕，生成行为已由摘要生成本身记录。
 */
public interface AuditReportArchiveService {

    /**
     * 归档一次生成的报告：口径与统计数字快照一并保存，返回归档 ID。
     */
    Long record(String keyword, String module, String username, String result,
        LocalDate startDay, LocalDate endDay, AuditAnalysisVO analysis, String html);

    List<AuditReportArchiveVO> recent();

    /**
     * 读取归档实体：不存在时拒绝；供详情与归档对比共用。
     */
    SysAuditReport load(Long id);

    AuditReportDetailVO detail(Long id);

    AuditReportArchiveVO toVO(SysAuditReport entity);
}
