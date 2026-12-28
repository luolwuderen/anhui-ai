package cn.com.css.biz.service;

import cn.com.css.biz.dto.ProjectBudgetSaveRequest;
import cn.com.css.biz.dto.ProjectFinanceVO;
import cn.com.css.biz.dto.ProjectRevenueSaveRequest;
import cn.com.css.biz.entity.BizProjectBudget;
import cn.com.css.biz.entity.BizProjectRevenueDetail;

/**
 * 项目预算明细、分类型收入测算明细维护。
 * 数据供 BudgetEvidenceResolver / RevenueEvidenceResolver 读取。
 */
public interface ProjectFinanceService {

    ProjectFinanceVO detail(Long projectId);

    BizProjectBudget saveBudget(Long projectId, ProjectBudgetSaveRequest request);

    void deleteBudget(Long projectId, Long rowId);

    BizProjectRevenueDetail saveRevenue(Long projectId, ProjectRevenueSaveRequest request);

    void deleteRevenue(Long projectId, Long rowId);
}
