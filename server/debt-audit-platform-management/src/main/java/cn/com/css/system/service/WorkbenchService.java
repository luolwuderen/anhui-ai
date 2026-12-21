package cn.com.css.system.service;

import cn.com.css.system.dto.AuditWorkbenchVO;
import cn.com.css.system.dto.SecurityWorkbenchVO;
import cn.com.css.system.dto.SystemWorkbenchVO;
import cn.com.css.system.dto.WorkbenchReportVO;

/**
 * 三员首页工作台：系统管理 / 授权与安全 / 审计。
 * 所有指标均来自系统表与运行时实测，不补默认值、不虚构数据；无数据时返回 0 或空列表由前端展示空态。
 */
public interface WorkbenchService {

    /**
     * 系统管理工作台：账号与部门规模、口令与锁定风险、运行时服务与资源。
     */
    SystemWorkbenchVO system();

    /**
     * 授权与安全工作台：授权进度、近 7 日授权量、登录态势与权限分布。
     */
    SecurityWorkbenchVO security();

    /**
     * 审计工作台：今日日志规模、结果分布、操作人 TOP 与核查待办。
     */
    AuditWorkbenchVO audit();

    /**
     * 工作台摘要：按角色口径实时聚合当前真实数据并生成自包含 HTML，生成行为写入审计留痕。
     */
    WorkbenchReportVO report(String type);
}
