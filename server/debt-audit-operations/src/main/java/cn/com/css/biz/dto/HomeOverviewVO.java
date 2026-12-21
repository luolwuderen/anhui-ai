package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

/**
 * 首页业务工作台概览。
 */
@Data
public class HomeOverviewVO {

    /** 待审核项目数（债务模块推送且尚未导入项目库） */
    private long pendingProjectCount;

    /** 本年度入库项目数 */
    private long totalProjectCount;

    /** 已纳入任务的项目数 */
    private long includedProjectCount;

    /** 任务覆盖率（百分比，0-100） */
    private int coverageRate;

    /** 未纳入任务的项目数 */
    private long unIncludedCount;

    /** 待人工复核项目数（未复核） */
    private long pendingReviewCount;

    /** 复核中项目数 */
    private long doingReviewCount;

    /** 本周新增待审核项目数 */
    private long weekNewPendingCount;

    /** 本周新增待审核项目所属批次，多个以顿号分隔 */
    private String weekNewBatches;

    /** 最近执行记录 */
    private List<HomeRunVO> recentRuns;
}
