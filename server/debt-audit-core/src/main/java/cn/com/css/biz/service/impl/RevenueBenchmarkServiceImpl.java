package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.RevenueBenchmarkSaveRequest;
import cn.com.css.biz.entity.BizRevenueBenchmark;
import cn.com.css.biz.mapper.BizRevenueBenchmarkMapper;
import cn.com.css.biz.service.RevenueBenchmarkService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.mapper.SysDictItemMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RevenueBenchmarkServiceImpl implements RevenueBenchmarkService {

    private static final String DICT_INCOME_TYPE = "revenue_income_type";
    private static final String STATUS_ENABLED = "ENABLED";
    private static final String STATUS_PENDING = "PENDING_DATA";
    private static final String STATUS_DISABLED = "DISABLED";

    private final BizRevenueBenchmarkMapper benchmarkMapper;
    private final SysDictItemMapper dictItemMapper;

    @Override
    public PageResult<BizRevenueBenchmark> page(PageQuery query, String incomeType, String status, String keyword) {
        Page<BizRevenueBenchmark> page = new Page<>(query.safePageNum(), query.safePageSize());
        LambdaQueryWrapper<BizRevenueBenchmark> wrapper = new LambdaQueryWrapper<BizRevenueBenchmark>()
                .eq(StringUtils.hasText(incomeType), BizRevenueBenchmark::getIncomeType, trim(incomeType))
                .eq(StringUtils.hasText(status), BizRevenueBenchmark::getStatus, trim(status))
                .and(StringUtils.hasText(keyword), w -> w
                        .like(BizRevenueBenchmark::getIncomeType, keyword.trim())
                        .or().like(BizRevenueBenchmark::getRegionName, keyword.trim())
                        .or().like(BizRevenueBenchmark::getSourceName, keyword.trim()))
                .orderByAsc(BizRevenueBenchmark::getIncomeType)
                .orderByAsc(BizRevenueBenchmark::getRegionCode)
                .orderByAsc(BizRevenueBenchmark::getDimensionCode)
                .orderByDesc(BizRevenueBenchmark::getId);
        Page<BizRevenueBenchmark> result = benchmarkMapper.selectPage(page, wrapper);
        return PageResult.of(result.getTotal(), result.getRecords());
    }

    @Transactional
    @Override
    public BizRevenueBenchmark save(RevenueBenchmarkSaveRequest request) {
        String incomeType = requireIncomeType(request.getIncomeType());
        String status = normalizeStatus(request.getStatus());
        String regionCode = StringUtils.hasText(request.getRegionCode())
                ? request.getRegionCode().trim().toUpperCase() : "ALL";
        String regionName = trim(request.getRegionName());
        if (!"ALL".equals(regionCode) && !StringUtils.hasText(regionName)) {
            throw new BizException("地区编码非 ALL 时必须填写地区名称");
        }
        if ("ALL".equals(regionCode) && !StringUtils.hasText(regionName)) {
            regionName = "通用基准";
        }
        String dimension = trim(request.getDimensionCode());

        if (STATUS_ENABLED.equals(status)) {
            validateEnabled(request);
        }

        Long id = request.getId();
        if (id == null) {
            Long duplicate = findDuplicateId(incomeType, regionCode, dimension, null);
            if (duplicate != null) {
                id = duplicate;
            }
        } else {
            BizRevenueBenchmark existing = benchmarkMapper.selectById(id);
            if (existing == null) {
                throw new BizException("收入基准不存在或已删除");
            }
            Long duplicate = findDuplicateId(incomeType, regionCode, dimension, id);
            if (duplicate != null) {
                throw new BizException("同收入类型、地区和细分维度的基准已存在（ID=" + duplicate + "）");
            }
        }

        if (id == null) {
            BizRevenueBenchmark entity = new BizRevenueBenchmark();
            apply(entity, request, incomeType, status, regionCode, regionName, dimension);
            benchmarkMapper.insert(entity);
            return benchmarkMapper.selectById(entity.getId());
        }

        benchmarkMapper.update(null, new LambdaUpdateWrapper<BizRevenueBenchmark>()
                .eq(BizRevenueBenchmark::getId, id)
                .set(BizRevenueBenchmark::getIncomeType, incomeType)
                .set(BizRevenueBenchmark::getDimensionCode, dimension)
                .set(BizRevenueBenchmark::getRegionCode, regionCode)
                .set(BizRevenueBenchmark::getRegionName, regionName)
                .set(BizRevenueBenchmark::getPriceUnit, trim(request.getPriceUnit()))
                .set(BizRevenueBenchmark::getPriceUpperLimit, request.getPriceUpperLimit())
                .set(BizRevenueBenchmark::getBaseFee, request.getBaseFee())
                .set(BizRevenueBenchmark::getRatePerUnit, request.getRatePerUnit())
                .set(BizRevenueBenchmark::getRateUpperLimit, request.getRateUpperLimit())
                .set(BizRevenueBenchmark::getQuantityUpperLimit, request.getQuantityUpperLimit())
                .set(BizRevenueBenchmark::getMonthsMax, request.getMonthsMax())
                .set(BizRevenueBenchmark::getGrowthLimit, request.getGrowthLimit())
                .set(BizRevenueBenchmark::getHistoricalAvgIncome, request.getHistoricalAvgIncome())
                .set(BizRevenueBenchmark::getIncomeUpperLimit, request.getIncomeUpperLimit())
                .set(BizRevenueBenchmark::getSourceName, trim(request.getSourceName()))
                .set(BizRevenueBenchmark::getSourceUrl, trim(request.getSourceUrl()))
                .set(BizRevenueBenchmark::getEffectiveDate, request.getEffectiveDate())
                .set(BizRevenueBenchmark::getStatus, status)
                .set(BizRevenueBenchmark::getRemark, trim(request.getRemark())));
        return benchmarkMapper.selectById(id);
    }

    @Transactional
    @Override
    public void delete(Long id) {
        if (id == null || benchmarkMapper.selectById(id) == null) {
            throw new BizException("收入基准不存在或已删除");
        }
        benchmarkMapper.deleteById(id);
    }

    private Long findDuplicateId(String incomeType, String regionCode, String dimension, Long excludeId) {
        List<BizRevenueBenchmark> rows = benchmarkMapper.selectList(new LambdaQueryWrapper<BizRevenueBenchmark>()
                .eq(BizRevenueBenchmark::getIncomeType, incomeType)
                .eq(BizRevenueBenchmark::getRegionCode, regionCode));
        return rows.stream()
                .filter(row -> Objects.equals(trim(row.getDimensionCode()), dimension))
                .map(BizRevenueBenchmark::getId)
                .filter(id -> excludeId == null || !id.equals(excludeId))
                .findFirst()
                .orElse(null);
    }

    private void validateEnabled(RevenueBenchmarkSaveRequest request) {
        if (!StringUtils.hasText(request.getSourceName())) {
            throw new BizException("启用基准前必须填写权威来源名称");
        }
        if (request.getEffectiveDate() == null) {
            throw new BizException("启用基准前必须填写生效日期");
        }
        BigDecimal[] values = {
                request.getPriceUpperLimit(), request.getBaseFee(), request.getRatePerUnit(),
                request.getRateUpperLimit(), request.getQuantityUpperLimit(), request.getMonthsMax(),
                request.getGrowthLimit(), request.getHistoricalAvgIncome(), request.getIncomeUpperLimit()
        };
        boolean hasThreshold = false;
        for (BigDecimal value : values) {
            if (value != null && value.compareTo(BigDecimal.ZERO) > 0) {
                hasThreshold = true;
                break;
            }
        }
        if (!hasThreshold) {
            throw new BizException("启用基准前至少维护一项大于 0 的阈值或均值");
        }
    }

    private String requireIncomeType(String code) {
        if (!StringUtils.hasText(code)) {
            throw new BizException("收入类型不能为空");
        }
        String normalized = code.trim();
        List<SysDictItem> items = dictItemMapper.selectListWithTenantFallback(
                new LambdaQueryWrapper<SysDictItem>()
                        .eq(SysDictItem::getTypeCode, DICT_INCOME_TYPE)
                        .eq(SysDictItem::getStatus, 1));
        Set<String> codes = items.stream().map(SysDictItem::getCode).collect(Collectors.toSet());
        if (!codes.contains(normalized)) {
            throw new BizException("收入类型不在 23 类收入目录内：" + normalized);
        }
        return normalized;
    }

    private String normalizeStatus(String status) {
        String value = StringUtils.hasText(status) ? status.trim().toUpperCase() : STATUS_PENDING;
        if (!Set.of(STATUS_ENABLED, STATUS_PENDING, STATUS_DISABLED).contains(value)) {
            throw new BizException("基准状态不合法：" + status);
        }
        return value;
    }

    private void apply(BizRevenueBenchmark entity, RevenueBenchmarkSaveRequest request,
                       String incomeType, String status, String regionCode,
                       String regionName, String dimension) {
        entity.setIncomeType(incomeType);
        entity.setDimensionCode(dimension);
        entity.setRegionCode(regionCode);
        entity.setRegionName(regionName);
        entity.setPriceUnit(trim(request.getPriceUnit()));
        entity.setPriceUpperLimit(request.getPriceUpperLimit());
        entity.setBaseFee(request.getBaseFee());
        entity.setRatePerUnit(request.getRatePerUnit());
        entity.setRateUpperLimit(request.getRateUpperLimit());
        entity.setQuantityUpperLimit(request.getQuantityUpperLimit());
        entity.setMonthsMax(request.getMonthsMax());
        entity.setGrowthLimit(request.getGrowthLimit());
        entity.setHistoricalAvgIncome(request.getHistoricalAvgIncome());
        entity.setIncomeUpperLimit(request.getIncomeUpperLimit());
        entity.setSourceName(trim(request.getSourceName()));
        entity.setSourceUrl(trim(request.getSourceUrl()));
        entity.setEffectiveDate(request.getEffectiveDate());
        entity.setStatus(status);
        entity.setRemark(trim(request.getRemark()));
    }

    private String trim(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
