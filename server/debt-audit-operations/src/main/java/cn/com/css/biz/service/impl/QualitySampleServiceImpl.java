package cn.com.css.biz.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.QualitySampleStatsVO;
import cn.com.css.biz.dto.QualitySampleVO;
import cn.com.css.biz.dto.SampleOptionVO;
import cn.com.css.biz.dto.SaveQualitySampleRequest;
import cn.com.css.biz.entity.BizPilotBatch;
import cn.com.css.biz.entity.BizPilotProject;
import cn.com.css.biz.entity.BizQualitySample;
import cn.com.css.biz.entity.BizTaskRunProjectItem;
import cn.com.css.biz.mapper.BizPilotBatchMapper;
import cn.com.css.biz.mapper.BizPilotProjectMapper;
import cn.com.css.biz.mapper.BizQualitySampleMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectItemMapper;
import cn.com.css.biz.service.PilotService;
import cn.com.css.biz.service.QualitySampleService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class QualitySampleServiceImpl implements QualitySampleService {

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyyMM");

    private final BizQualitySampleMapper sampleMapper;
    private final BizPilotBatchMapper batchMapper;
    private final BizPilotProjectMapper pilotProjectMapper;
    private final BizTaskRunProjectItemMapper runItemMapper;
    private final PilotService pilotService;

    @Override
    public PageResult<QualitySampleVO> page(PageQuery query, Long batchId, String result, String keyword) {
        Page<QualitySampleVO> page = new Page<>(query.safePageNum(), query.safePageSize());
        IPage<QualitySampleVO> rows = sampleMapper.selectSamplePage(page, batchId, result, keyword);
        return PageResult.of(rows.getTotal(), rows.getRecords());
    }

    @Override
    public QualitySampleStatsVO stats(Long batchId) {
        QualitySampleStatsVO stats = sampleMapper.selectSampleStats(batchId);
        return stats == null ? new QualitySampleStatsVO() : stats;
    }

    @Override
    public List<SampleOptionVO> options(Long batchId) {
        BizPilotBatch batch = pilotService.require(batchId);
        List<SampleOptionVO> options = new ArrayList<>();
        List<BizPilotProject> projects = pilotProjectMapper.selectRowsByBatch(batchId);
        Map<Long, List<BizTaskRunProjectItem>> items = new LinkedHashMap<>();
        if (batch.getRunId() != null) {
            items = runItemMapper.selectByRunId(batch.getRunId()).stream()
                    .collect(Collectors.groupingBy(BizTaskRunProjectItem::getProjectId,
                            LinkedHashMap::new, Collectors.toList()));
        }
        for (BizPilotProject project : projects) {
            SampleOptionVO option = new SampleOptionVO();
            option.setPilotProjectId(project.getId());
            option.setProjectId(project.getProjectId());
            option.setProjectCode(project.getProjectCode());
            option.setProjectName(project.getProjectName());
            for (BizTaskRunProjectItem item : items.getOrDefault(project.getProjectId(), List.of())) {
                if (item.getDim() == null || item.getDim().isBlank()) {
                    continue;
                }
                SampleOptionVO.ItemOption itemOption = new SampleOptionVO.ItemOption();
                itemOption.setItemSort(item.getSort());
                itemOption.setDim(item.getDim());
                itemOption.setAiConclusion(item.getConclusion());
                option.getItems().add(itemOption);
            }
            options.add(option);
        }
        return options;
    }

    @Transactional
    @Override
    public Long create(SaveQualitySampleRequest request) {
        BizPilotBatch batch = pilotService.require(request.getBatchId());
        BizPilotProject pilotProject = pilotProjectMapper.selectById(request.getPilotProjectId());
        if (pilotProject == null || !batch.getId().equals(pilotProject.getBatchId())) {
            throw new BizException("抽检项目不属于该试点批次");
        }
        LoginUser user = CurrentUserHolder.get();
        String aiConclusion = blankToNull(request.getAiConclusion());
        if (aiConclusion == null) {
            aiConclusion = findAiConclusion(batch, pilotProject.getProjectId(), request.getDim());
        }
        String humanConclusion = request.getHumanConclusion().trim();
        BizQualitySample sample = new BizQualitySample();
        sample.setSampleNo(nextSampleNo());
        sample.setBatchId(batch.getId());
        sample.setPilotProjectId(pilotProject.getId());
        sample.setProjectId(pilotProject.getProjectId());
        sample.setProjectCode(pilotProject.getProjectCode());
        sample.setProjectName(pilotProject.getProjectName());
        sample.setDim(request.getDim().trim());
        sample.setItemSort(request.getItemSort());
        sample.setAiConclusion(aiConclusion);
        sample.setHumanConclusion(humanConclusion);
        sample.setConsistent(aiConclusion != null && aiConclusion.equals(humanConclusion) ? 1 : 0);
        sample.setSampleType(request.getSampleType() == null || request.getSampleType().isBlank()
                ? BizQualitySample.TYPE_RANDOM : request.getSampleType());
        sample.setStatus(BizQualitySample.STATUS_DONE);
        sample.setDiffReason(blankToNull(request.getDiffReason()));
        sample.setSampleBy(displayName(user));
        sample.setSampleTime(LocalDateTime.now());
        sample.setRemark(request.getRemark());
        sample.setCreateTime(LocalDateTime.now());
        sample.setUpdateTime(LocalDateTime.now());
        sampleMapper.insert(sample);
        refreshBatchStats(batch.getId());
        return sample.getId();
    }

    private void refreshBatchStats(Long batchId) {
        QualitySampleStatsVO stats = sampleMapper.selectSampleStats(batchId);
        BizPilotBatch update = new BizPilotBatch();
        update.setId(batchId);
        update.setSampleCount(stats.getTotal() == null ? 0 : stats.getTotal());
        update.setConsistentCount(stats.getConsistent() == null ? 0 : stats.getConsistent());
        update.setConsistencyRate(stats.getRate());
        update.setUpdateTime(LocalDateTime.now());
        batchMapper.updateById(update);
    }

    private String findAiConclusion(BizPilotBatch batch, Long projectId, String dim) {
        if (batch.getRunId() == null) {
            return null;
        }
        return runItemMapper.selectByRunId(batch.getRunId()).stream()
                .filter(item -> projectId.equals(item.getProjectId()) && dim != null && dim.equals(item.getDim()))
                .map(BizTaskRunProjectItem::getConclusion)
                .filter(value -> value != null && !value.isBlank())
                .findFirst()
                .orElse(null);
    }

    private String nextSampleNo() {
        String prefix = "QC-" + MONTH.format(LocalDate.now()) + "-";
        int seq = sampleMapper.countByNoPrefix(prefix) + 1;
        return prefix + String.format("%03d", seq);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String displayName(LoginUser user) {
        if (user == null) {
            return "系统";
        }
        return user.getRealName() == null || user.getRealName().isBlank()
                ? user.getUsername() : user.getRealName();
    }
}
