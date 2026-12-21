package cn.com.css.system.service.impl;

import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.dto.AcceptanceStatsVO;
import cn.com.css.system.dto.UpdateAcceptanceRequest;
import cn.com.css.system.entity.SysAcceptanceCase;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.mapper.SysAcceptanceCaseMapper;
import cn.com.css.system.mapper.SysDictItemMapper;
import cn.com.css.system.service.AcceptanceService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

/**
 * {@link AcceptanceService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class AcceptanceServiceImpl implements AcceptanceService {

    private final SysAcceptanceCaseMapper caseMapper;
    private final SysDictItemMapper dictItemMapper;
    private final AuditService auditService;

    @Override
    public PageResult<SysAcceptanceCase> page(PageQuery query, String module, String result, String keyword) {
        LambdaQueryWrapper<SysAcceptanceCase> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(module != null && !module.isBlank(), SysAcceptanceCase::getModule, module)
                .eq(result != null && !result.isBlank(), SysAcceptanceCase::getResult, result)
                .and(keyword != null && !keyword.isBlank(), w -> w
                        .like(SysAcceptanceCase::getCaseNo, keyword)
                        .or().like(SysAcceptanceCase::getName, keyword))
                .orderByAsc(SysAcceptanceCase::getCaseNo);
        IPage<SysAcceptanceCase> page = caseMapper.selectPage(
                new Page<>(query.safePageNum(), query.safePageSize()), wrapper);
        return PageResult.of(page.getTotal(), page.getRecords());
    }

    @Override
    public AcceptanceStatsVO stats() {
        List<SysAcceptanceCase> cases = caseMapper.selectList(null);
        AcceptanceStatsVO vo = new AcceptanceStatsVO();
        vo.setTotal(cases.size());
        vo.setPass(cases.stream().filter(c -> "PASS".equals(c.getResult())).count());
        vo.setFail(cases.stream().filter(c -> "FAIL".equals(c.getResult())).count());
        vo.setBlocked(cases.stream().filter(c -> "BLOCKED".equals(c.getResult())).count());
        vo.setPending(cases.stream().filter(c -> "PENDING".equals(c.getResult())).count());
        long executed = vo.getPass() + vo.getFail() + vo.getBlocked();
        vo.setExecuted(executed);
        vo.setPassRate(executed <= 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(vo.getPass() * 100.0 / executed).setScale(2, RoundingMode.HALF_UP));
        return vo;
    }

    @Override
    public void update(Long id, UpdateAcceptanceRequest request) {
        SysAcceptanceCase entity = caseMapper.selectById(id);
        if (entity == null) {
            throw new BizException("验收用例不存在");
        }
        String before = "结果=" + entity.getResult() + ";缺陷=" + entity.getDefectLevel();
        SysAcceptanceCase update = new SysAcceptanceCase();
        update.setId(id);
        update.setResult(request.getResult());
        update.setExecutor(request.getExecutor());
        update.setDefectLevel(request.getDefectLevel());
        update.setRemark(request.getRemark());
        update.setExecuteTime("PENDING".equals(request.getResult()) ? null : LocalDateTime.now());
        caseMapper.updateById(update);
        auditService.record("验收管理", "执行验收用例", entity.getCaseNo(), "SUCCESS",
                "变更前[" + before + "] 变更后[结果=" + request.getResult()
                        + ";缺陷=" + request.getDefectLevel() + "]");
    }

    @Override
    public byte[] exportCsv() {
        List<SysAcceptanceCase> cases = caseMapper.selectList(new LambdaQueryWrapper<SysAcceptanceCase>()
                .orderByAsc(SysAcceptanceCase::getCaseNo));
        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("用例编号,所属模块,用例名称,执行步骤,预期结果,执行结果,执行人,执行时间,缺陷级别,备注\n");
        for (SysAcceptanceCase item : cases) {
            csv.append(cell(item.getCaseNo())).append(',')
                    .append(cell(dictName("acceptance_module", item.getModule()))).append(',')
                    .append(cell(item.getName())).append(',')
                    .append(cell(item.getSteps())).append(',')
                    .append(cell(item.getExpected())).append(',')
                    .append(cell(dictName("acceptance_result", item.getResult()))).append(',')
                    .append(cell(item.getExecutor())).append(',')
                    .append(cell(item.getExecuteTime() == null ? "" : item.getExecuteTime().toString())).append(',')
                    .append(cell(dictName("defect_level", item.getDefectLevel()))).append(',')
                    .append(cell(item.getRemark())).append('\n');
        }
        auditService.record("验收管理", "导出验收报告", "sys_acceptance_case", "SUCCESS",
                "导出用例 " + cases.size() + " 条");
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private String dictName(String typeCode, String code) {
        if (code == null) {
            return "";
        }
        SysDictItem item = dictItemMapper.selectOne(new LambdaQueryWrapper<SysDictItem>()
                .eq(SysDictItem::getTypeCode, typeCode)
                .eq(SysDictItem::getCode, code)
                .last("limit 1"));
        return item == null ? code : item.getName();
    }

    private String cell(String value) {
        if (value == null) {
            return "";
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }
}
