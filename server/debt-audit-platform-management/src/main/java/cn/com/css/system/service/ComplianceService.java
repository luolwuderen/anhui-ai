package cn.com.css.system.service;

import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.system.dto.ComplianceStatsVO;
import cn.com.css.system.dto.UpdateComplianceRequest;
import cn.com.css.system.entity.SysComplianceItem;

/**
 * 等保自查：条款清单、结论与整改状态维护、统计与导出。
 */
public interface ComplianceService {

    PageResult<SysComplianceItem> page(PageQuery query, String category, String result, String keyword);

    ComplianceStatsVO stats();

    void update(Long id, UpdateComplianceRequest request);

    byte[] exportCsv();
}
