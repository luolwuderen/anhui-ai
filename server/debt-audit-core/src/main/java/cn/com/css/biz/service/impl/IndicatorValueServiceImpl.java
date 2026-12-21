package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.IndicatorCorrectionRequest;
import cn.com.css.biz.entity.BizIndicatorValue;
import cn.com.css.biz.entity.BizIndicatorValueLog;
import cn.com.css.biz.mapper.BizIndicatorValueLogMapper;
import cn.com.css.biz.mapper.BizIndicatorValueMapper;
import cn.com.css.biz.service.IndicatorValueService;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link IndicatorValueService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class IndicatorValueServiceImpl implements IndicatorValueService {

    private final BizIndicatorValueMapper valueMapper;
    private final BizIndicatorValueLogMapper valueLogMapper;

    @Override
    public List<BizIndicatorValue> list(Long projectId, Long indicatorId) {
        return valueMapper.selectList(new LambdaQueryWrapper<BizIndicatorValue>()
                .eq(projectId != null, BizIndicatorValue::getProjectId, projectId)
                .eq(indicatorId != null, BizIndicatorValue::getIndicatorId, indicatorId)
                .orderByAsc(BizIndicatorValue::getIndicatorCode)
                .orderByAsc(BizIndicatorValue::getRoundNo));
    }

    @Override
    public Map<String, BizIndicatorValue> effectiveValues(Long projectId) {
        if (projectId == null) {
            return Map.of();
        }
        List<BizIndicatorValue> rows = valueMapper.selectList(new LambdaQueryWrapper<BizIndicatorValue>()
                .eq(BizIndicatorValue::getProjectId, projectId)
                .orderByDesc(BizIndicatorValue::getRoundNo)
                .orderByDesc(BizIndicatorValue::getId)
                .last("limit 1000"));
        Map<String, BizIndicatorValue> latest = new LinkedHashMap<>();
        Map<String, BizIndicatorValue> corrected = new LinkedHashMap<>();
        if (rows != null) {
            for (BizIndicatorValue row : rows) {
                String code = row.getIndicatorCode();
                if (code == null) {
                    continue;
                }
                latest.putIfAbsent(code, row);
                if (Integer.valueOf(1).equals(row.getCorrected()) && hasText(row.getValueText())) {
                    corrected.putIfAbsent(code, row);
                }
            }
        }
        Map<String, BizIndicatorValue> effective = new LinkedHashMap<>();
        latest.forEach((code, row) -> effective.put(code, corrected.getOrDefault(code, row)));
        return effective;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    @Override
    @Transactional
    public void replaceRunValues(Long runId, Long projectId, List<BizIndicatorValue> values) {
        if (runId == null || projectId == null) {
            throw new BizException("保存工作流指标值缺少任务运行或项目标识");
        }
        valueMapper.delete(new LambdaQueryWrapper<BizIndicatorValue>()
                .eq(BizIndicatorValue::getRunId, runId)
                .eq(BizIndicatorValue::getProjectId, projectId));
        if (values == null || values.isEmpty()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        for (BizIndicatorValue value : values) {
            value.setId(null);
            value.setRunId(runId);
            value.setProjectId(projectId);
            if (value.getRoundNo() == null) {
                value.setRoundNo(1);
            }
            if (value.getCorrected() == null) {
                value.setCorrected(0);
            }
            value.setCreateTime(now);
            value.setUpdateTime(now);
            valueMapper.insert(value);
        }
    }

    @Override
    public List<BizIndicatorValueLog> logs(Long valueId) {
        return valueLogMapper.selectList(new LambdaQueryWrapper<BizIndicatorValueLog>()
                .eq(BizIndicatorValueLog::getValueId, valueId)
                .orderByDesc(BizIndicatorValueLog::getId));
    }

    @Transactional
    @Override
    public BizIndicatorValue correct(Long valueId, IndicatorCorrectionRequest request, String operator) {
        BizIndicatorValue value = valueMapper.selectById(valueId);
        if (value == null) {
            throw new BizException("指标值不存在或已删除");
        }
        BizIndicatorValueLog log = new BizIndicatorValueLog();
        log.setValueId(valueId);
        log.setRoundNo(value.getRoundNo());
        log.setBeforeValue(value.getValueText());
        log.setAfterValue(request.getValue().trim());
        log.setReason(request.getReason());
        log.setOperator(operator);
        log.setCreateTime(LocalDateTime.now());
        valueLogMapper.insert(log);

        value.setValueText(request.getValue().trim());
        value.setCorrected(1);
        if (value.getMissingReason() != null) {
            value.setMissingReason(null);
        }
        value.setUpdateTime(LocalDateTime.now());
        valueMapper.updateById(value);
        return value;
    }
}
