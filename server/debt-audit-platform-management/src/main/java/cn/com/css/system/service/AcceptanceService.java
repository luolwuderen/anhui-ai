package cn.com.css.system.service;

import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.system.dto.AcceptanceStatsVO;
import cn.com.css.system.dto.UpdateAcceptanceRequest;
import cn.com.css.system.entity.SysAcceptanceCase;

/**
 * 一期验收：验收用例清单、执行结果登记、统计与验收报告数据导出。
 */
public interface AcceptanceService {

    PageResult<SysAcceptanceCase> page(PageQuery query, String module, String result, String keyword);

    AcceptanceStatsVO stats();

    void update(Long id, UpdateAcceptanceRequest request);

    byte[] exportCsv();
}
