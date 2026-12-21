package cn.com.css.biz.service;

import cn.com.css.biz.dto.ParseCreateRequest;
import cn.com.css.biz.dto.ParseStatsVO;
import cn.com.css.biz.entity.BizParseLog;
import cn.com.css.biz.entity.BizParseTask;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;

import java.util.List;

/**
 * 文档解析任务：状态机、解析路由、失败重试与解析日志（T04-03/04/05/06/07）。
 * 接入 {@link DocumentParseClient} 真实解析服务后走真实 OCR / 版面 / 表格 / 印章；
 * 未接入服务、未提供文件地址或调用失败时降级为本地兜底，置信度取中性值并在结果与日志中标注“非真实解析”。
 */
public interface ParseService {

    PageResult<BizParseTask> page(PageQuery query, String keyword, String status, String parseRoute);

    ParseStatsVO stats();

    List<BizParseLog> logs(Long taskId);

    BizParseTask create(ParseCreateRequest request);

    /**
     * 执行 / 重试解析（T11-06 资源隔离）：解析在独立队列额度内执行，避免并发解析挤占模型与规则调用。
     */
    BizParseTask execute(Long id);

    /** 人工纠正材料类型：置信度置 1，来源标记 MANUAL，并写入解析日志 */
    BizParseTask correctDocType(Long id, String docType);
}
