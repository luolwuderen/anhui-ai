package cn.com.css.system.service;

import cn.com.css.system.dto.AuditAnalysisVO;
import cn.com.css.system.dto.AuditAnomaliesVO;
import cn.com.css.system.dto.AuditAttentionVO;
import cn.com.css.system.dto.AuditCompareVO;
import cn.com.css.system.dto.AuditExportFile;
import cn.com.css.system.dto.AuditIntegrityVO;
import cn.com.css.system.dto.AuditLogDetailVO;
import cn.com.css.system.dto.AuditLoginCheckVO;
import cn.com.css.system.dto.AuditObjectDetailVO;
import cn.com.css.system.dto.AuditObjectListVO;
import cn.com.css.system.dto.AuditObjectRiskListVO;
import cn.com.css.system.dto.AuditOperatorBaselineListVO;
import cn.com.css.system.dto.AuditReportCompareVO;
import cn.com.css.system.dto.AuditReportVO;
import cn.com.css.system.dto.AuditThresholdVO;
import cn.com.css.system.dto.AuditTimelineVO;

import java.util.List;

/**
 * 审计工作台：日志检索统计、哈希链完整性校验、日志详情追溯、异常行为核查与导出留痕。
 * 统计口径完全来自 sys_audit_log / sys_login_log，不做默认值填充；校验只比对 prev_hash 与相邻记录的链式关系。
 */
public interface AuditInsightService {

    AuditAnalysisVO analysis(String keyword, String module, String username, String result,
        String startDate, String endDate);

    /**
     * 区间对比：当前区间与上一等长区间按模块、操作人对比条数差，输出新增/增加 TOP 与减少 TOP，
     * 用于定位新出现的异常来源；口径与当前检索条件一致，只读不写留痕。
     */
    AuditCompareVO compare(String keyword, String module, String username, String result,
        String startDate, String endDate);

    /**
     * 归档报告对比：总数/失败数使用归档快照值，模块与操作人分布按归档保存的筛选口径重新统计；
     * 差异方向为「对照（右）- 基准（左）」，只读不写留痕。
     */
    AuditReportCompareVO compareArchives(Long leftId, Long rightId);

    List<String> modules();

    /**
     * 链式关系校验：逐条比对 prev_hash 与上一条 hash；数据量大时只校验最近 INTEGRITY_LIMIT 条。
     * 同时定位断点日志：回显实际/应然上一条哈希与断点类型，并补充操作人、模块与对象等字段。
     */
    AuditIntegrityVO integrity();

    /**
     * 导出哈希断点清单：复用完整性校验结果生成 CSV，并写入一条审计留痕。
     */
    AuditExportFile exportIntegrityBreaks();

    /**
     * 单条日志详情：读取字段快照，并比对与前后记录的哈希链式关系。
     */
    AuditLogDetailVO detail(Long id);

    /**
     * 异常行为核查：失败登录、高频操作人、越权授予被拒与夜间操作，按所选日期区间实时聚合。
     */
    AuditAnomaliesVO anomalies(String startDate, String endDate);

    /**
     * 登录与会话联动核查：登录结果来自登录日志，在线会话与来源 IP 按 status=1 实时统计。
     */
    AuditLoginCheckVO loginCheck(String username, String startDate, String endDate);

    /**
     * 操作人行为时间线：合并操作日志与登录日志，按发生时间倒序，超出上限截断。
     */
    AuditTimelineVO timeline(String username, String startDate, String endDate);

    /**
     * 审计对象追踪：按模块 + 操作对象聚合近区间操作规模，取操作次数 TOP，供下钻查看对象全生命周期。
     */
    AuditObjectListVO objects(String keyword, String startDate, String endDate);

    /**
     * 对象全生命周期：精确匹配模块与对象，返回规模、首末操作时间与操作明细；
     * 当对象为用户实体（sys_user#id）时，关联该账号的登录事件，便于核查账号行为。
     */
    AuditObjectDetailVO objectDetail(String module, String target, String startDate, String endDate);

    /**
     * 操作对象风险画像：在对象聚合口径上叠加失败比、夜间占比、越权关联与高频变更四个维度，
     * 按系统阈值归一后加权为 0—100 风险分，输出风险分排序榜与处置建议，回显核查处置状态；
     * disposal 支持按未处置或处置状态筛选，点击对象可继续下钻。
     */
    AuditObjectRiskListVO objectRisk(String keyword, String startDate, String endDate, String disposal);

    /**
     * 操作人行为基线画像：以同一筛选条件下的区间整体（失败率、夜间占比、人均操作量）为基线，
     * 对操作量前 200 的账号计算失败率、夜间占比、越权关联与操作量四维偏离分，
     * 输出按偏离分排序的 TOP 8、常用时段与主要模块；只读查询，不写留痕。
     */
    AuditOperatorBaselineListVO operatorBaseline(String keyword, String module, String username,
        String result, String startDate, String endDate);

    /**
     * 阈值命中关注清单：复用分析口径与异常核查结果，统一输出命中状态、当前值与阈值条件；
     * 命中项优先展示，并给出前端可直接执行的明细动作。
     */
    AuditAttentionVO attention(String startDate, String endDate);

    /**
     * 审计摘要报告：服务端按当前筛选条件实时聚合并生成自包含 HTML，生成行为写入审计留痕，
     * 同时把报告内容与口径归档，便于后续回看与再次下载。
     */
    AuditReportVO report(String keyword, String module, String username, String result,
        String startDate, String endDate);

    /**
     * 审计阈值：一次读取 sys_param，缺失或非法时回落默认值并限制取值范围。
     */
    AuditThresholdVO thresholds();

    /**
     * 按当前筛选条件导出 CSV（UTF-8 BOM、字段转义）：支持全部、仅失败、仅非工作时间三种范围，
     * hour 非空时仅导出该发生小时的记录；同时写入导出记录与审计留痕。
     */
    AuditExportFile exportCsv(String keyword, String module, String username, String result,
        String startDate, String endDate, String scope, Integer hour);
}
