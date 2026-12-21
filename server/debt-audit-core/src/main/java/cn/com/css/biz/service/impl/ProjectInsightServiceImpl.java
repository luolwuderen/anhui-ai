package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.ProjectIndicatorVO;
import cn.com.css.biz.dto.ProjectKnowledgeVO;
import cn.com.css.biz.dto.ProjectRuleHitVO;
import cn.com.css.biz.entity.BizIndicatorValue;
import cn.com.css.biz.entity.BizKbLib;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizTaskRunProjectItem;
import cn.com.css.biz.mapper.BizIndicatorValueMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectItemMapper;
import cn.com.css.biz.service.KbService;
import cn.com.css.biz.service.KbVisibilityService;
import cn.com.css.biz.service.ProjectInsightService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * {@link ProjectInsightService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class ProjectInsightServiceImpl implements ProjectInsightService {

    private final BizTaskRunProjectItemMapper runItemMapper;
    private final BizIndicatorValueMapper indicatorValueMapper;
    private final BizProjectMapper projectMapper;
    private final KbService kbService;

    @Override
    public List<ProjectRuleHitVO> ruleHits(Long taskId, Long projectId) {
        List<BizTaskRunProjectItem> items = runItemMapper.selectList(new LambdaQueryWrapper<BizTaskRunProjectItem>()
                .eq(BizTaskRunProjectItem::getTaskId, taskId)
                .eq(BizTaskRunProjectItem::getProjectId, projectId)
                .orderByAsc(BizTaskRunProjectItem::getSort)
                .orderByAsc(BizTaskRunProjectItem::getId));
        if (items.isEmpty()) {
            return List.of();
        }
        Long latestRunId = items.stream()
                .map(BizTaskRunProjectItem::getRunId)
                .filter(Objects::nonNull)
                .max(Long::compareTo)
                .orElse(null);
        List<ProjectRuleHitVO> result = new ArrayList<>();
        for (BizTaskRunProjectItem item : items) {
            if (latestRunId != null && !latestRunId.equals(item.getRunId())) {
                continue;
            }
            ProjectRuleHitVO vo = new ProjectRuleHitVO();
            vo.setId(item.getId());
            vo.setDim(item.getDim());
            vo.setRuleCode(item.getRuleCode());
            vo.setRuleDesc(item.getRuleDesc());
            vo.setRiskLevel(item.getRiskLevel());
            vo.setConclusion(item.getConclusion());
            vo.setBasis(item.getBasis());
            vo.setHint(item.getHint());
            vo.setSummary(item.getSummary());
            vo.setLocationFile(item.getLocationFile());
            vo.setLocationField(item.getLocationField());
            vo.setConfirmResult(item.getConfirmResult());
            vo.setConfirmOpinion(item.getConfirmOpinion());
            vo.setConfirmed(item.getConfirmed());
            vo.setRunId(item.getRunId());
            result.add(vo);
        }
        return result;
    }

    @Override
    public List<ProjectIndicatorVO> indicators(Long projectId) {
        List<BizIndicatorValue> values = indicatorValueMapper.selectList(new LambdaQueryWrapper<BizIndicatorValue>()
                .eq(BizIndicatorValue::getProjectId, projectId)
                .orderByDesc(BizIndicatorValue::getRoundNo)
                .orderByDesc(BizIndicatorValue::getId));
        if (values.isEmpty()) {
            return List.of();
        }
        Map<String, BizIndicatorValue> latest = new LinkedHashMap<>();
        Map<String, BizIndicatorValue> corrected = new LinkedHashMap<>();
        for (BizIndicatorValue value : values) {
            String key = value.getIndicatorCode() != null ? value.getIndicatorCode() : String.valueOf(value.getIndicatorId());
            latest.putIfAbsent(key, value);
            if (Integer.valueOf(1).equals(value.getCorrected())
                    && value.getValueText() != null && !value.getValueText().isBlank()) {
                corrected.putIfAbsent(key, value);
            }
        }
        Map<String, BizIndicatorValue> effective = new LinkedHashMap<>();
        latest.forEach((key, value) -> effective.put(key, corrected.getOrDefault(key, value)));
        List<ProjectIndicatorVO> result = new ArrayList<>();
        effective.values().stream()
                .sorted(Comparator.comparing(value -> value.getIndicatorCode() == null ? "" : value.getIndicatorCode()))
                .forEach(value -> {
                    ProjectIndicatorVO vo = new ProjectIndicatorVO();
                    vo.setIndicatorCode(value.getIndicatorCode());
                    vo.setIndicatorName(value.getIndicatorName());
                    vo.setRoundNo(value.getRoundNo());
                    vo.setValueText(value.getValueText());
                    vo.setUnit(value.getUnit());
                    vo.setSourceDoc(value.getSourceDoc());
                    vo.setSourcePage(value.getSourcePage());
                    vo.setSourceFragment(value.getSourceFragment());
                    vo.setConfidence(value.getConfidence());
                    vo.setMissingReason(value.getMissingReason());
                    vo.setCorrected(value.getCorrected());
                    result.add(vo);
                });
        return result;
    }

    @Override
    public ProjectKnowledgeVO knowledge(Long projectId, Integer topK) {
        BizProject project = projectMapper.selectById(projectId);
        String keyword = project == null || project.getProjectName() == null || project.getProjectName().isBlank()
                ? "项目" + projectId
                : project.getProjectName();
        int limit = topK == null ? 6 : Math.min(Math.max(topK, 1), 20);
        BizKbLib projectLib = kbService.visibleProjectLib(projectId);
        ProjectKnowledgeVO vo = new ProjectKnowledgeVO();
        if (projectLib != null) {
            vo.setScope(KbVisibilityService.SCOPE_PROJECT);
            vo.setLibId(projectLib.getId());
            vo.setLibName(projectLib.getName());
            vo.setResults(kbService.search(keyword, projectLib.getId(), limit));
        } else {
            vo.setScope(KbVisibilityService.SCOPE_GLOBAL);
            vo.setResults(kbService.search(keyword, null, limit));
        }
        return vo;
    }
}
