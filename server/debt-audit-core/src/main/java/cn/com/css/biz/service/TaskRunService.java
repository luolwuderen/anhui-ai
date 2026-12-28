package cn.com.css.biz.service;

import cn.com.css.biz.dto.ExecRecordVO;
import cn.com.css.biz.dto.ExecTaskVO;
import cn.com.css.biz.dto.ExecWorkbenchVO;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;

import java.util.List;

public interface TaskRunService {

    PageResult<ExecTaskVO> page(PageQuery query, String keyword, String publishStatus, String execStatus);

    ExecWorkbenchVO workbench(Long taskId);

    /**
     * 人工发起新一轮执行：为任务下全部项目建立执行明细后异步推进。
     */
    Long execute(Long taskId);

    /**
     * 定时触发入口：由调度线程调用，不依赖登录上下文，仅校验任务自身状态与配置。
     */
    Long executeScheduled(Long taskId);

    /**
     * 事件触发的增量轮次：仅执行指定且仍在任务清单内的项目，任务项目总数仍按完整清单维护。
     */
    Long executeProjectsScheduled(Long taskId, List<Long> projectIds);

    /**
     * 终止本轮执行：已完成结果保留，未完成项目回到待执行。
     */
    void stop(Long runId);

    List<ExecRecordVO> records(Long taskId);
}
