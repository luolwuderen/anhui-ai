package cn.com.css.system.service;

import cn.com.css.system.dto.AuditDisposalVO;
import cn.com.css.system.dto.AuditRuleEvalVO;
import cn.com.css.system.dto.AuditRuleSaveRequest;
import cn.com.css.system.dto.AuditRuleVO;

import java.util.List;

/**
 * 自定义异常规则：指标 + 比较符 + 阈值的组合规则，评估时对当前区间统计指标逐条判定。
 * 规则只影响提示与命中清单，不修改任何日志数据。
 */
public interface AuditRuleService {

    /**
     * 规则列表：按创建顺序倒序，返回条件文案与启用状态。
     */
    List<AuditRuleVO> list();

    /**
     * 新增或更新规则：校验指标与比较符，写入审计留痕。
     */
    AuditRuleVO save(AuditRuleSaveRequest request);

    /**
     * 删除规则：不存在时拒绝，删除写审计留痕。
     */
    void remove(Long id);

    /**
     * 区间评估：对启用的规则逐条比较当前区间指标，返回命中情况与命中数。
     */
    AuditRuleEvalVO evaluate(String startDate, String endDate);

    /**
     * 命中规则一键登记待跟进处置：以「审计规则 · sys_audit_rule#id」为处置对象，
     * 复用对象核查处置闭环（同对象覆盖、写审计留痕）；当前区间未命中时拒绝登记。
     */
    AuditDisposalVO followUp(Long id, String startDate, String endDate);
}
