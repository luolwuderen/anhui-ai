package cn.com.css.open.service;

import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.open.dto.OpenDictItemVO;
import cn.com.css.open.dto.OpenIndicatorVO;
import cn.com.css.open.dto.OpenProjectVO;
import cn.com.css.open.dto.OpenReportVO;
import cn.com.css.open.dto.OpenTaskCreateRequest;
import cn.com.css.open.dto.OpenTaskCreateVO;
import cn.com.css.open.dto.OpenTaskStatusVO;

import java.util.List;

/**
 * 开放接口业务（T11-13）：只读查询为主，另提供创建审核任务（草稿）的写接口。
 *
 * <p>租户由鉴权过滤器写入 {@code TenantContext}，所有查询经租户插件自动限定在当前应用绑定的租户内；
 * 返回字段经过裁剪，不暴露报告正文、文件明细、规则配置等内部数据。
 */
public interface OpenApiService {

    PageResult<OpenProjectVO> projects(PageQuery query, String keyword, String region, String batch);

    OpenProjectVO project(Long id);

    /** 指标值：返回该项目最近一轮执行提取的指标，未提取到时带缺失原因。 */
    List<OpenIndicatorVO> indicators(Long projectId);

    OpenTaskStatusVO taskStatus(Long taskId);

    /** 报告详情：仅状态与结论摘要，不返回正文。 */
    OpenReportVO report(Long id);

    List<OpenDictItemVO> dictItems(String typeCode);

    /**
     * 创建审核任务（草稿）：落草稿任务并绑定项目，由平台侧确认后发布执行。
     *
     * <p>requestId 为幂等键：同一应用重复提交返回首次创建的任务；并发重复由唯一键兜底回滚。
     */
    OpenTaskCreateVO createAuditTask(String appKey, OpenTaskCreateRequest request);
}
