package cn.com.css.biz.service;

import cn.com.css.biz.dto.HomeBatchStatVO;
import cn.com.css.biz.dto.HomeOverviewVO;
import cn.com.css.biz.dto.HomePendingProjectVO;
import cn.com.css.biz.dto.HomeTaskCoverageVO;

import java.util.List;

/**
 * 首页业务工作台：关键指标、我的待办与最近执行记录。
 */
public interface HomeService {

    HomeOverviewVO overview();

    /**
     * 项目总数按发行批次分布：项目库按批次统计总数与已评审数，
     * 债务模块待审核项目按批次补充待审核数。
     */
    List<HomeBatchStatVO> batchStats();

    List<HomePendingProjectVO> pendingProjects();

    /**
     * 已纳入任务的项目覆盖明细，项目范围按任务配置归类。
     */
    List<HomeTaskCoverageVO> taskCoverage();
}
