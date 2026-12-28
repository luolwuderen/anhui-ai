package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.ProjectBudgetSaveRequest;
import cn.com.css.biz.dto.ProjectFinanceVO;
import cn.com.css.biz.dto.ProjectRevenueSaveRequest;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizProjectBudget;
import cn.com.css.biz.entity.BizProjectRevenueDetail;
import cn.com.css.biz.mapper.BizProjectBudgetMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizProjectRevenueDetailMapper;
import cn.com.css.biz.service.ProjectFinanceService;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.mapper.SysDictItemMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProjectFinanceServiceImpl implements ProjectFinanceService {

    private static final String DICT_INCOME_TYPE = "revenue_income_type";
    private static final String DICT_PRICING_BASIS = "revenue_pricing_basis";

    private final BizProjectMapper projectMapper;
    private final BizProjectBudgetMapper budgetMapper;
    private final BizProjectRevenueDetailMapper revenueMapper;
    private final SysDictItemMapper dictItemMapper;

    @Override
    public ProjectFinanceVO detail(Long projectId) {
        BizProject project = requireProject(projectId);
        ProjectFinanceVO vo = new ProjectFinanceVO();
        vo.setProjectId(project.getId());
        vo.setProjectName(project.getProjectName());
        vo.setProjectCode(project.getProjectCode());
        vo.setBudgets(budgetMapper.selectList(new LambdaQueryWrapper<BizProjectBudget>()
                .eq(BizProjectBudget::getProjectId, projectId)
                .orderByAsc(BizProjectBudget::getBudgetYear)
                .orderByAsc(BizProjectBudget::getId)));
        vo.setRevenues(revenueMapper.selectList(new LambdaQueryWrapper<BizProjectRevenueDetail>()
                .eq(BizProjectRevenueDetail::getProjectId, projectId)
                .orderByAsc(BizProjectRevenueDetail::getIncomeYear)
                .orderByAsc(BizProjectRevenueDetail::getIncomeType)
                .orderByAsc(BizProjectRevenueDetail::getId)));
        return vo;
    }

    @Transactional
    @Override
    public BizProjectBudget saveBudget(Long projectId, ProjectBudgetSaveRequest request) {
        requireProject(projectId);
        String year = request.getBudgetYear().trim();
        Long rowId = request.getId();
        if (rowId != null) {
            requireBudget(projectId, rowId);
        }

        BizProjectBudget existing = budgetMapper.selectOne(new LambdaQueryWrapper<BizProjectBudget>()
                .eq(BizProjectBudget::getProjectId, projectId)
                .eq(BizProjectBudget::getBudgetYear, year)
                .last("LIMIT 1"));
        if (existing != null && !existing.getId().equals(rowId)) {
            if (rowId == null) {
                rowId = existing.getId();
            } else {
                throw new BizException("该项目 " + year + " 年度预算已存在（编号 " + existing.getId() + "），请勿重复维护");
            }
        }

        if (rowId == null) {
            BizProjectBudget entity = new BizProjectBudget();
            entity.setProjectId(projectId);
            applyBudget(entity, request, year);
            budgetMapper.insert(entity);
            return budgetMapper.selectById(entity.getId());
        }

        budgetMapper.update(null, new LambdaUpdateWrapper<BizProjectBudget>()
                .eq(BizProjectBudget::getId, rowId)
                .eq(BizProjectBudget::getProjectId, projectId)
                .set(BizProjectBudget::getBudgetYear, year)
                .set(BizProjectBudget::getOperatingIncome, request.getOperatingIncome())
                .set(BizProjectBudget::getOperatingCost, request.getOperatingCost())
                .set(BizProjectBudget::getBondFinancingAmount, request.getBondFinancingAmount())
                .set(BizProjectBudget::getMarketFinancingAmount, request.getMarketFinancingAmount())
                .set(BizProjectBudget::getBondRepayAmount, request.getBondRepayAmount())
                .set(BizProjectBudget::getBondInterestAmount, request.getBondInterestAmount())
                .set(BizProjectBudget::getMarketRepayAmount, request.getMarketRepayAmount())
                .set(BizProjectBudget::getCumulativeBalance, request.getCumulativeBalance())
                .set(BizProjectBudget::getCoverageRatio, request.getCoverageRatio())
                .set(BizProjectBudget::getRemark, trimToNull(request.getRemark())));
        return budgetMapper.selectById(rowId);
    }

    @Transactional
    @Override
    public void deleteBudget(Long projectId, Long rowId) {
        requireBudget(projectId, rowId);
        budgetMapper.deleteById(rowId);
    }

    @Transactional
    @Override
    public BizProjectRevenueDetail saveRevenue(Long projectId, ProjectRevenueSaveRequest request) {
        requireProject(projectId);
        String incomeType = requireDictCode(DICT_INCOME_TYPE, request.getIncomeType(), "收入类型");
        String pricingBasis = StringUtils.hasText(request.getPricingBasisType())
                ? requireDictCode(DICT_PRICING_BASIS, request.getPricingBasisType(), "定价依据类型")
                : null;
        String year = request.getIncomeYear().trim();
        String dimension = trimToNull(request.getDimensionCode());
        validateRevenueNumbers(request);

        Long rowId = request.getId();
        if (rowId != null) {
            requireRevenue(projectId, rowId);
        }

        List<BizProjectRevenueDetail> sameYearType = revenueMapper.selectList(
                new LambdaQueryWrapper<BizProjectRevenueDetail>()
                        .eq(BizProjectRevenueDetail::getProjectId, projectId)
                        .eq(BizProjectRevenueDetail::getIncomeType, incomeType)
                        .eq(BizProjectRevenueDetail::getIncomeYear, year));
        BizProjectRevenueDetail duplicate = sameYearType.stream()
                .filter(row -> Objects.equals(normalize(row.getDimensionCode()), dimension))
                .findFirst()
                .orElse(null);
        if (duplicate != null && !duplicate.getId().equals(rowId)) {
            if (rowId == null) {
                rowId = duplicate.getId();
            } else {
                throw new BizException("该项目 " + year + " 年度、收入类型及维度的明细已存在（编号 "
                        + duplicate.getId() + "），请勿重复维护");
            }
        }

        if (rowId == null) {
            BizProjectRevenueDetail entity = new BizProjectRevenueDetail();
            entity.setProjectId(projectId);
            applyRevenue(entity, request, incomeType, pricingBasis, year, dimension);
            revenueMapper.insert(entity);
            return revenueMapper.selectById(entity.getId());
        }

        revenueMapper.update(null, new LambdaUpdateWrapper<BizProjectRevenueDetail>()
                .eq(BizProjectRevenueDetail::getId, rowId)
                .eq(BizProjectRevenueDetail::getProjectId, projectId)
                .set(BizProjectRevenueDetail::getIncomeType, incomeType)
                .set(BizProjectRevenueDetail::getDimensionCode, dimension)
                .set(BizProjectRevenueDetail::getIncomeYear, year)
                .set(BizProjectRevenueDetail::getPriceUnit, trimToNull(request.getPriceUnit()))
                .set(BizProjectRevenueDetail::getUnitPrice, request.getUnitPrice())
                .set(BizProjectRevenueDetail::getQuantity, request.getQuantity())
                .set(BizProjectRevenueDetail::getScaleAmount, request.getScaleAmount())
                .set(BizProjectRevenueDetail::getUsageRate, request.getUsageRate())
                .set(BizProjectRevenueDetail::getTurnoverCount, request.getTurnoverCount())
                .set(BizProjectRevenueDetail::getServiceMonths, request.getServiceMonths())
                .set(BizProjectRevenueDetail::getOperatingDays, request.getOperatingDays())
                .set(BizProjectRevenueDetail::getUnitConsumption, request.getUnitConsumption())
                .set(BizProjectRevenueDetail::getAnnualIncome, request.getAnnualIncome())
                .set(BizProjectRevenueDetail::getHistoryIncome, request.getHistoryIncome())
                .set(BizProjectRevenueDetail::getApprovedAmount, request.getApprovedAmount())
                .set(BizProjectRevenueDetail::getPricingBasisType, pricingBasis)
                .set(BizProjectRevenueDetail::getPricingBasisDesc, trimToNull(request.getPricingBasisDesc()))
                .set(BizProjectRevenueDetail::getAuthoritativeRef, normalizeFlag(request.getAuthoritativeRef()))
                .set(BizProjectRevenueDetail::getSpecialApprovalStatus,
                        normalizeTriState(request.getSpecialApprovalStatus()))
                .set(BizProjectRevenueDetail::getApprovalRef, trimToNull(request.getApprovalRef()))
                .set(BizProjectRevenueDetail::getCalcNote, trimToNull(request.getCalcNote())));
        return revenueMapper.selectById(rowId);
    }

    @Transactional
    @Override
    public void deleteRevenue(Long projectId, Long rowId) {
        requireRevenue(projectId, rowId);
        revenueMapper.deleteById(rowId);
    }

    private BizProject requireProject(Long projectId) {
        if (projectId == null) {
            throw new BizException("项目参数不完整");
        }
        BizProject project = projectMapper.selectById(projectId);
        if (project == null) {
            throw new BizException("项目不存在或已删除");
        }
        return project;
    }

    private void requireBudget(Long projectId, Long rowId) {
        BizProjectBudget row = budgetMapper.selectById(rowId);
        if (row == null || !Objects.equals(row.getProjectId(), projectId)) {
            throw new BizException("预算明细不存在或不属于当前项目");
        }
    }

    private void requireRevenue(Long projectId, Long rowId) {
        BizProjectRevenueDetail row = revenueMapper.selectById(rowId);
        if (row == null || !Objects.equals(row.getProjectId(), projectId)) {
            throw new BizException("收入明细不存在或不属于当前项目");
        }
    }

    private void applyBudget(BizProjectBudget entity, ProjectBudgetSaveRequest request, String year) {
        entity.setBudgetYear(year);
        entity.setOperatingIncome(request.getOperatingIncome());
        entity.setOperatingCost(request.getOperatingCost());
        entity.setBondFinancingAmount(request.getBondFinancingAmount());
        entity.setMarketFinancingAmount(request.getMarketFinancingAmount());
        entity.setBondRepayAmount(request.getBondRepayAmount());
        entity.setBondInterestAmount(request.getBondInterestAmount());
        entity.setMarketRepayAmount(request.getMarketRepayAmount());
        entity.setCumulativeBalance(request.getCumulativeBalance());
        entity.setCoverageRatio(request.getCoverageRatio());
        entity.setRemark(trimToNull(request.getRemark()));
    }

    private void applyRevenue(BizProjectRevenueDetail entity, ProjectRevenueSaveRequest request,
                              String incomeType, String pricingBasis, String year, String dimension) {
        entity.setIncomeType(incomeType);
        entity.setDimensionCode(dimension);
        entity.setIncomeYear(year);
        entity.setPriceUnit(trimToNull(request.getPriceUnit()));
        entity.setUnitPrice(request.getUnitPrice());
        entity.setQuantity(request.getQuantity());
        entity.setScaleAmount(request.getScaleAmount());
        entity.setUsageRate(request.getUsageRate());
        entity.setTurnoverCount(request.getTurnoverCount());
        entity.setServiceMonths(request.getServiceMonths());
        entity.setOperatingDays(request.getOperatingDays());
        entity.setUnitConsumption(request.getUnitConsumption());
        entity.setAnnualIncome(request.getAnnualIncome());
        entity.setHistoryIncome(request.getHistoryIncome());
        entity.setApprovedAmount(request.getApprovedAmount());
        entity.setPricingBasisType(pricingBasis);
        entity.setPricingBasisDesc(trimToNull(request.getPricingBasisDesc()));
        entity.setAuthoritativeRef(normalizeFlag(request.getAuthoritativeRef()));
        entity.setSpecialApprovalStatus(normalizeTriState(request.getSpecialApprovalStatus()));
        entity.setApprovalRef(trimToNull(request.getApprovalRef()));
        entity.setCalcNote(trimToNull(request.getCalcNote()));
    }

    private void validateRevenueNumbers(ProjectRevenueSaveRequest request) {
        if (request.getServiceMonths() != null
                && (request.getServiceMonths() < 1 || request.getServiceMonths() > 12)) {
            throw new BizException("计费月份应在 1—12 之间");
        }
        if (request.getOperatingDays() != null
                && (request.getOperatingDays() < 1 || request.getOperatingDays() > 366)) {
            throw new BizException("年度运营天数应在 1—366 之间");
        }
        if (request.getAuthoritativeRef() != null
                && request.getAuthoritativeRef() != 0 && request.getAuthoritativeRef() != 1) {
            throw new BizException("权威依据标识只能为 0 或 1");
        }
        Integer approval = request.getSpecialApprovalStatus();
        if (approval != null && approval != 0 && approval != 1) {
            throw new BizException("专项证明状态只能为 0、1 或空（未知）");
        }
    }

    private String requireDictCode(String dictType, String code, String label) {
        if (!StringUtils.hasText(code)) {
            throw new BizException(label + "不能为空");
        }
        String normalized = code.trim();
        List<SysDictItem> items = dictItemMapper.selectListWithTenantFallback(
                new LambdaQueryWrapper<SysDictItem>()
                        .eq(SysDictItem::getTypeCode, dictType)
                        .eq(SysDictItem::getStatus, 1));
        Set<String> codes = items.stream().map(SysDictItem::getCode).collect(Collectors.toSet());
        if (!codes.contains(normalized)) {
            throw new BizException(label + "不在系统字典范围内：" + normalized);
        }
        return normalized;
    }

    private Integer normalizeFlag(Integer value) {
        if (value == null) {
            return null;
        }
        return value == 1 ? 1 : 0;
    }

    private Integer normalizeTriState(Integer value) {
        if (value == null) {
            return null;
        }
        return value == 1 ? 1 : 0;
    }

    private String normalize(String value) {
        return trimToNull(value);
    }

    private String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }
}
