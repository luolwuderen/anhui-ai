package cn.com.css.biz.dto;

import cn.com.css.biz.entity.BizProjectBudget;
import cn.com.css.biz.entity.BizProjectRevenueDetail;
import lombok.Data;

import java.util.List;

/**
 * 项目财务明细维护页数据：收支预算年度行 + 分类型收入测算行。
 */
@Data
public class ProjectFinanceVO {

    private Long projectId;
    private String projectName;
    private String projectCode;
    private List<BizProjectBudget> budgets;
    private List<BizProjectRevenueDetail> revenues;
}
