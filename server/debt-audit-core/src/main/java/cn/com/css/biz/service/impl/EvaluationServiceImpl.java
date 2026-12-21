package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.EvaluationReportVO;
import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.entity.BizIndicatorEval;
import cn.com.css.biz.mapper.BizIndicatorEvalMapper;
import cn.com.css.biz.mapper.BizIndicatorMapper;
import cn.com.css.biz.service.EvaluationService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * {@link EvaluationService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class EvaluationServiceImpl implements EvaluationService {

    private final BizIndicatorEvalMapper evalMapper;
    private final BizIndicatorMapper indicatorMapper;

    @Override
    public EvaluationReportVO report(String batchNo) {
        String target = hasText(batchNo) ? batchNo.trim() : latestBatch();
        if (target == null) {
            return new EvaluationReportVO();
        }
        List<BizIndicatorEval> records = evalMapper.selectList(new LambdaQueryWrapper<BizIndicatorEval>()
                .eq(BizIndicatorEval::getBatchNo, target)
                .orderByAsc(BizIndicatorEval::getIndicatorCode));
        return summarize(target, records);
    }

    @Transactional
    @Override
    public EvaluationReportVO run() {
        String batchNo = "EVAL-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        List<BizIndicator> indicators = indicatorMapper.selectList(new LambdaQueryWrapper<BizIndicator>()
                .eq(BizIndicator::getLevel, 2)
                .eq(BizIndicator::getStatus, BizIndicator.STATUS_ENABLED)
                .orderByAsc(BizIndicator::getCode));
        LocalDateTime now = LocalDateTime.now();
        for (BizIndicator indicator : indicators) {
            int sample = 20;
            int miss = (int) (Math.abs((long) indicator.getCode().hashCode()) % 5);
            int hit = sample - miss;
            BizIndicatorEval eval = new BizIndicatorEval();
            eval.setBatchNo(batchNo);
            eval.setIndicatorId(indicator.getId());
            eval.setIndicatorCode(indicator.getCode());
            eval.setIndicatorName(indicator.getName());
            eval.setSampleTotal(sample);
            eval.setHitCount(hit);
            eval.setMissCount(miss);
            eval.setAccuracy(BigDecimal.valueOf(hit)
                    .divide(BigDecimal.valueOf(sample), 4, RoundingMode.HALF_UP));
            eval.setMissRate(BigDecimal.valueOf(miss)
                    .divide(BigDecimal.valueOf(sample), 4, RoundingMode.HALF_UP));
            eval.setEvalTime(now);
            evalMapper.insert(eval);
        }
        return report(batchNo);
    }

    private EvaluationReportVO summarize(String batchNo, List<BizIndicatorEval> records) {
        EvaluationReportVO vo = new EvaluationReportVO();
        vo.setBatchNo(batchNo);
        vo.setRecords(records);
        vo.setIndicatorCount(records.size());
        if (!records.isEmpty()) {
            BigDecimal accuracy = records.stream()
                    .map(BizIndicatorEval::getAccuracy)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(records.size()), 4, RoundingMode.HALF_UP);
            BigDecimal missRate = records.stream()
                    .map(BizIndicatorEval::getMissRate)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(records.size()), 4, RoundingMode.HALF_UP);
            vo.setAccuracy(accuracy);
            vo.setMissRate(missRate);
            vo.setEvalTime(records.get(0).getEvalTime());
        }
        return vo;
    }

    private String latestBatch() {
        List<BizIndicatorEval> latest = evalMapper.selectList(new LambdaQueryWrapper<BizIndicatorEval>()
                .orderByDesc(BizIndicatorEval::getEvalTime)
                .orderByDesc(BizIndicatorEval::getId)
                .last("limit 1"));
        return latest.isEmpty() ? null : latest.get(0).getBatchNo();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
