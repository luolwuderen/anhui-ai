package cn.com.css.biz.workflow.node;

import cn.com.css.biz.entity.BizProjectArchive;
import cn.com.css.biz.entity.BizProjectBudget;
import cn.com.css.biz.mapper.BizProjectArchiveMapper;
import cn.com.css.biz.mapper.BizProjectBudgetMapper;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 第三批收支预算证据解析：按年度预算明细汇总 E/F/I/K 列、累计结存、收支匹配和覆盖倍数。
 * 表中没有数据时不下发 BUD_READY，规则输出依据不足，不伪造预算表合计。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BudgetEvidenceResolver {

    private static final String SUFFIX = "@BUD";

    private final BizProjectBudgetMapper budgetMapper;
    private final BizProjectArchiveMapper archiveMapper;
    private final SysParamMapper paramMapper;

    public Map<String, Object> resolve(Long projectId) {
        Map<String, Object> vars = new LinkedHashMap<>();
        if (projectId == null) {
            return vars;
        }
        List<BizProjectBudget> rows;
        try {
            rows = budgetMapper.selectList(new LambdaQueryWrapper<BizProjectBudget>()
                    .eq(BizProjectBudget::getProjectId, projectId)
                    .orderByAsc(BizProjectBudget::getBudgetYear)
                    .orderByAsc(BizProjectBudget::getId));
        } catch (RuntimeException e) {
            log.warn("读取收支预算明细失败 projectId={}: {}", projectId, e.toString());
            return vars;
        }
        if (rows == null || rows.isEmpty()) {
            vars.put("BUD_ISSUE_STEP_APPLICABLE" + SUFFIX, 0);
            return vars;
        }

        BigDecimal income = BigDecimal.ZERO;
        BigDecimal cost = BigDecimal.ZERO;
        BigDecimal bondFinancing = BigDecimal.ZERO;
        BigDecimal marketFinancing = BigDecimal.ZERO;
        BigDecimal bondRepay = BigDecimal.ZERO;
        BigDecimal bondInterest = BigDecimal.ZERO;
        BigDecimal marketRepay = BigDecimal.ZERO;
        BigDecimal minCoverage = null;
        List<String> problems = new ArrayList<>();
        List<String> yearSummaries = new ArrayList<>();

        boolean incomeCostMissing = false;
        boolean incomeCostInvalid = false;
        boolean balanceMissing = false;
        boolean balanceInvalid = false;
        boolean coverageComplete = true;
        boolean bondDataPresent = false;
        boolean issueStepOk = true;
        BigDecimal issueStep = decimalParam("review.apply_amount.step_wan", new BigDecimal("100"));

        for (BizProjectBudget row : rows) {
            income = add(income, row.getOperatingIncome());
            cost = add(cost, row.getOperatingCost());
            bondFinancing = add(bondFinancing, row.getBondFinancingAmount());
            marketFinancing = add(marketFinancing, row.getMarketFinancingAmount());
            bondRepay = add(bondRepay, row.getBondRepayAmount());
            bondInterest = add(bondInterest, row.getBondInterestAmount());
            marketRepay = add(marketRepay, row.getMarketRepayAmount());

            if (row.getOperatingIncome() == null || row.getOperatingCost() == null) {
                incomeCostMissing = true;
                problems.add(nullToUnknown(row.getBudgetYear()) + "年度收入或成本缺失");
            } else if (row.getOperatingIncome().compareTo(BigDecimal.ZERO) <= 0
                    || row.getOperatingCost().compareTo(BigDecimal.ZERO) <= 0) {
                incomeCostInvalid = true;
                problems.add(nullToUnknown(row.getBudgetYear()) + "年度仅有收入或成本，或金额非正");
            }
            if (row.getCumulativeBalance() == null) {
                balanceMissing = true;
                problems.add(nullToUnknown(row.getBudgetYear()) + "年度累计现金结存缺失");
            } else if (row.getCumulativeBalance().compareTo(BigDecimal.ZERO) < 0) {
                balanceInvalid = true;
                problems.add(nullToUnknown(row.getBudgetYear()) + "年度累计现金结存为负");
            }
            if (row.getBondFinancingAmount() != null || row.getBondRepayAmount() != null) {
                bondDataPresent = true;
            }
            if (row.getBondFinancingAmount() != null
                    && row.getBondFinancingAmount().remainder(issueStep).compareTo(BigDecimal.ZERO) != 0) {
                issueStepOk = false;
                problems.add(nullToUnknown(row.getBudgetYear()) + "年度债券发行金额不满足"
                        + issueStep.stripTrailingZeros().toPlainString() + "万元整数倍");
            }

            BigDecimal coverage = resolveCoverage(row);
            if (coverage == null) {
                coverageComplete = false;
            } else {
                minCoverage = minCoverage == null ? coverage : minCoverage.min(coverage);
            }
            yearSummaries.add(nullToUnknown(row.getBudgetYear()) + "年：收入"
                    + money(row.getOperatingIncome()) + "、成本" + money(row.getOperatingCost())
                    + "、债券融资" + money(row.getBondFinancingAmount())
                    + "、债券还本" + money(row.getBondRepayAmount())
                    + "、市场化融资" + money(row.getMarketFinancingAmount())
                    + "、市场化还本" + money(row.getMarketRepayAmount()));
        }

        boolean bondBalanceOk = comparableEqual(bondFinancing, bondRepay);
        boolean marketBalanceOk = comparableEqual(marketFinancing, marketRepay);
        if (!bondBalanceOk) {
            problems.add("债券融资合计 " + money(bondFinancing) + " 与债券还本合计 " + money(bondRepay) + " 不一致");
        }
        if (!marketBalanceOk) {
            problems.add("市场化融资合计 " + money(marketFinancing) + " 与市场化还本合计 " + money(marketRepay) + " 不一致");
        }

        BigDecimal totalFinancing = bondFinancing.add(marketFinancing);
        BigDecimal investAmount = readInvestAmount(projectId);
        boolean investPresent = investAmount != null;
        boolean investPositive = investPresent && investAmount.compareTo(BigDecimal.ZERO) > 0;
        boolean investMatch = true;
        if (investPositive) {
            investMatch = totalFinancing.compareTo(investAmount) >= 0
                    || comparableEqual(totalFinancing, investAmount);
            if (!investMatch) {
                problems.add("融资合计 " + money(totalFinancing) + " 小于项目总投资 " + money(investAmount));
            }
        } else if (investPresent) {
            problems.add("项目总投资为0或无效");
        }

        BigDecimal threshold = decimalParam("review.coverage.min_ratio", new BigDecimal("1.20"));
        boolean coverageOk = coverageComplete && minCoverage != null
                && minCoverage.compareTo(threshold) > 0;
        if (coverageComplete && minCoverage != null && !coverageOk) {
            problems.add("最低年度本息覆盖倍数 " + scale(minCoverage) + " 未大于 " + threshold);
        }

        boolean requiredDataComplete = !incomeCostMissing && !balanceMissing
                && bondDataPresent && investPresent;
        boolean numericOk = !incomeCostInvalid && !balanceInvalid && bondBalanceOk
                && marketBalanceOk && investPositive && investMatch && issueStepOk;

        vars.put("BUD_READY" + SUFFIX, 1);
        vars.put("BUD_YEAR_COUNT" + SUFFIX, rows.size());
        vars.put("BUD_INCOME_TOTAL" + SUFFIX, scale(income));
        vars.put("BUD_COST_TOTAL" + SUFFIX, scale(cost));
        vars.put("BUD_BOND_FINANCING_TOTAL" + SUFFIX, scale(bondFinancing));
        vars.put("BUD_BOND_REPAY_TOTAL" + SUFFIX, scale(bondRepay));
        vars.put("BUD_MARKET_FINANCING_TOTAL" + SUFFIX, scale(marketFinancing));
        vars.put("BUD_MARKET_REPAY_TOTAL" + SUFFIX, scale(marketRepay));
        vars.put("BUD_BOND_BALANCE_OK" + SUFFIX, bondBalanceOk ? 1 : 0);
        vars.put("BUD_MARKET_BALANCE_OK" + SUFFIX, marketBalanceOk ? 1 : 0);
        vars.put("BUD_INCOME_COST_COMPLETE" + SUFFIX,
                (!incomeCostMissing && !incomeCostInvalid) ? 1 : 0);
        vars.put("BUD_CASH_BALANCE_OK" + SUFFIX,
                (!balanceMissing && !balanceInvalid) ? 1 : 0);
        vars.put("BUD_FINANCING_INVEST_OK" + SUFFIX, (investPositive && investMatch) ? 1 : 0);
        vars.put("BUD_ISSUE_STEP_APPLICABLE" + SUFFIX, bondDataPresent ? 1 : 0);
        if (bondDataPresent) {
            vars.put("BUD_ISSUE_STEP_OK" + SUFFIX, issueStepOk ? 1 : 0);
        }
        if (minCoverage != null) {
            vars.put("BUD_COVERAGE_RATIO" + SUFFIX, scale(minCoverage));
        }
        if (coverageComplete && minCoverage != null) {
            vars.put("BUD_COVERAGE_OK" + SUFFIX, coverageOk ? 1 : 0);
        }
        // 缺字段属于“依据不足”，不下发 BUD_OK；字段齐全后的数值异常才明确判不通过。
        if (requiredDataComplete) {
            vars.put("BUD_OK" + SUFFIX, numericOk ? 1 : 0);
        }
        String detail = String.join("\n", yearSummaries);
        if (!problems.isEmpty()) {
            detail += "\n问题：" + String.join("；", problems);
        }
        vars.put("BUD_DETAIL" + SUFFIX, detail.length() > 1500 ? detail.substring(0, 1500) : detail);
        return vars;
    }

    private BigDecimal resolveCoverage(BizProjectBudget row) {
        if (row.getCoverageRatio() != null) {
            return row.getCoverageRatio();
        }
        BigDecimal debtService = nullToZero(row.getBondRepayAmount())
                .add(nullToZero(row.getBondInterestAmount()))
                .add(nullToZero(row.getMarketRepayAmount()));
        if (debtService.compareTo(BigDecimal.ZERO) <= 0
                || row.getOperatingIncome() == null || row.getOperatingCost() == null) {
            return null;
        }
        BigDecimal netIncome = row.getOperatingIncome().subtract(row.getOperatingCost());
        if (netIncome.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        return netIncome.divide(debtService, 4, RoundingMode.HALF_UP);
    }

    private BigDecimal readInvestAmount(Long projectId) {
        try {
            BizProjectArchive archive = archiveMapper.selectById(projectId);
            return archive == null ? null : archive.getInvestAmount();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private boolean comparableEqual(BigDecimal a, BigDecimal b) {
        // 预算表金额通常保留两位小数；容忍 1 万元以内的四舍五入差异。
        return a.subtract(b).abs().compareTo(BigDecimal.ONE) <= 0;
    }

    private BigDecimal add(BigDecimal a, BigDecimal b) {
        return b == null ? a : a.add(b);
    }

    private BigDecimal nullToZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private BigDecimal scale(BigDecimal value) {
        return value.setScale(4, RoundingMode.HALF_UP).stripTrailingZeros();
    }

    private String money(BigDecimal value) {
        if (value == null) {
            return "缺失";
        }
        return value.stripTrailingZeros().toPlainString() + "万元";
    }

    private String nullToUnknown(String year) {
        return year == null || year.isBlank() ? "未标注年度" : year;
    }

    private BigDecimal decimalParam(String key, BigDecimal defaultValue) {
        try {
            List<SysParam> rows = paramMapper.selectParams(List.of(key));
            if (rows != null && !rows.isEmpty()) {
                String raw = rows.get(0).getParamValue();
                if (raw == null || raw.isBlank()) {
                    raw = rows.get(0).getDefaultValue();
                }
                if (raw != null && !raw.isBlank()) {
                    return new BigDecimal(raw.replaceAll("[^0-9.\\-]", ""));
                }
            }
        } catch (RuntimeException ignored) {
            // 使用默认阈值。
        }
        return defaultValue;
    }
}
