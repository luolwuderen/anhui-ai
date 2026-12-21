package cn.com.css.system.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.dto.ComplianceStatsVO;
import cn.com.css.system.dto.UpdateComplianceRequest;
import cn.com.css.system.entity.SysComplianceItem;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.mapper.SysComplianceItemMapper;
import cn.com.css.system.mapper.SysDictItemMapper;
import cn.com.css.system.service.ComplianceService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * {@link ComplianceService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class ComplianceServiceImpl implements ComplianceService {

    private final SysComplianceItemMapper itemMapper;
    private final SysDictItemMapper dictItemMapper;
    private final AuditService auditService;

    @Override
    public PageResult<SysComplianceItem> page(PageQuery query, String category, String result, String keyword) {
        LambdaQueryWrapper<SysComplianceItem> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(category != null && !category.isBlank(), SysComplianceItem::getCategory, category)
                .eq(result != null && !result.isBlank(), SysComplianceItem::getResult, result)
                .and(keyword != null && !keyword.isBlank(), w -> w
                        .like(SysComplianceItem::getClauseNo, keyword)
                        .or().like(SysComplianceItem::getRequirement, keyword))
                .orderByAsc(SysComplianceItem::getCategory)
                .orderByAsc(SysComplianceItem::getClauseNo);
        IPage<SysComplianceItem> page = itemMapper.selectPage(
                new Page<>(query.safePageNum(), query.safePageSize()), wrapper);
        return PageResult.of(page.getTotal(), page.getRecords());
    }

    @Override
    public ComplianceStatsVO stats() {
        List<SysComplianceItem> items = itemMapper.selectList(null);
        ComplianceStatsVO vo = new ComplianceStatsVO();
        vo.setTotal(items.size());
        vo.setPass(items.stream().filter(i -> "PASS".equals(i.getResult())).count());
        vo.setFail(items.stream().filter(i -> "FAIL".equals(i.getResult())).count());
        vo.setRisk(items.stream().filter(i -> "RISK".equals(i.getResult())).count());
        vo.setPending(items.stream().filter(i -> "PENDING".equals(i.getResult())).count());
        vo.setNa(items.stream().filter(i -> "NA".equals(i.getResult())).count());
        vo.setRectified(items.stream().filter(i -> "DONE".equals(i.getRectifyStatus())).count());
        long effective = vo.getTotal() - vo.getNa();
        vo.setRate(effective <= 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(vo.getPass() * 100.0 / effective).setScale(2, RoundingMode.HALF_UP));
        return vo;
    }

    @Override
    public void update(Long id, UpdateComplianceRequest request) {
        SysComplianceItem item = itemMapper.selectById(id);
        if (item == null) {
            throw new BizException("自查条款不存在");
        }
        String before = describe(item);
        SysComplianceItem update = new SysComplianceItem();
        update.setId(id);
        update.setResult(request.getResult());
        update.setEvidence(request.getEvidence());
        update.setRectifyStatus(request.getRectifyStatus());
        update.setOwner(request.getOwner());
        update.setOperator(CurrentUserHolder.get().getUsername());
        itemMapper.updateById(update);
        auditService.record("等保自查", "更新自查结论", item.getClauseNo(), "SUCCESS",
                "变更前[" + before + "] 变更后[" + describe(update) + "]");
    }

    @Override
    public byte[] exportCsv() {
        List<SysComplianceItem> items = itemMapper.selectList(new LambdaQueryWrapper<SysComplianceItem>()
                .orderByAsc(SysComplianceItem::getCategory)
                .orderByAsc(SysComplianceItem::getClauseNo));
        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("条款分类,条款号,条款要求,检查方法,自查结论,条款级别,整改状态,责任人,证据与说明,更新时间\n");
        for (SysComplianceItem item : items) {
            csv.append(cell(dictName("compliance_category", item.getCategory()))).append(',')
                    .append(cell(item.getClauseNo())).append(',')
                    .append(cell(item.getRequirement())).append(',')
                    .append(cell(item.getCheckMethod())).append(',')
                    .append(cell(dictName("compliance_result", item.getResult()))).append(',')
                    .append(cell(dictName("compliance_level", item.getLevel()))).append(',')
                    .append(cell(dictName("rectify_status", item.getRectifyStatus()))).append(',')
                    .append(cell(item.getOwner())).append(',')
                    .append(cell(item.getEvidence())).append(',')
                    .append(cell(item.getUpdateTime() == null ? "" : item.getUpdateTime().toString()))
                    .append('\n');
        }
        auditService.record("等保自查", "导出自查表", "sys_compliance_item", "SUCCESS",
                "导出条款 " + items.size() + " 条");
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

    private String describe(SysComplianceItem item) {
        return "结论=" + item.getResult() + ";整改=" + item.getRectifyStatus() + ";责任人=" + item.getOwner();
    }

    private String cell(String value) {
        if (value == null) {
            return "";
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }
}
