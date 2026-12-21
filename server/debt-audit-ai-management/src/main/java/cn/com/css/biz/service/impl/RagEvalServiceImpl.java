package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.KbSearchResultVO;
import cn.com.css.biz.dto.RagEvalBoardVO;
import cn.com.css.biz.dto.RagEvalCaseRequest;
import cn.com.css.biz.dto.RagEvalCaseVO;
import cn.com.css.biz.dto.RagEvalCompareVO;
import cn.com.css.biz.dto.RagEvalRunRequest;
import cn.com.css.biz.entity.BizKbDoc;
import cn.com.css.biz.entity.BizKbLib;
import cn.com.css.biz.entity.BizRagEvalBatch;
import cn.com.css.biz.entity.BizRagEvalCase;
import cn.com.css.biz.entity.BizRagEvalDetail;
import cn.com.css.biz.mapper.BizKbDocMapper;
import cn.com.css.biz.mapper.BizKbLibMapper;
import cn.com.css.biz.mapper.BizRagEvalBatchMapper;
import cn.com.css.biz.mapper.BizRagEvalCaseMapper;
import cn.com.css.biz.mapper.BizRagEvalDetailMapper;
import cn.com.css.biz.service.KbService;
import cn.com.css.biz.service.RagEvalService;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * {@link RagEvalService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class RagEvalServiceImpl implements RagEvalService {

    private static final int DEFAULT_TOP_K = 5;
    private static final int MAX_TOP_K = 20;
    private static final int MAX_CASES_PER_RUN = 100;
    private static final int MAX_KEYWORDS_CHARS = 500;
    private static final int RECENT_BATCH_LIMIT = 20;
    private static final int DEFAULT_BOARD_LIMIT = 20;
    private static final int MAX_BOARD_LIMIT = 50;
    private static final Set<String> CASE_STATUS = Set.of(
            BizRagEvalCase.STATUS_ENABLED, BizRagEvalCase.STATUS_DISABLED);
    private static final DateTimeFormatter BATCH_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final BizRagEvalCaseMapper caseMapper;
    private final BizRagEvalBatchMapper batchMapper;
    private final BizRagEvalDetailMapper detailMapper;
    private final BizKbDocMapper docMapper;
    private final BizKbLibMapper libMapper;
    private final KbService kbService;

    @Override
    public List<RagEvalCaseVO> cases(Long libId, String status) {
        List<BizRagEvalCase> cases = caseMapper.selectList(new LambdaQueryWrapper<BizRagEvalCase>()
                .eq(libId != null, BizRagEvalCase::getLibId, libId)
                .eq(status != null && !status.isBlank(), BizRagEvalCase::getStatus, status)
                .orderByAsc(BizRagEvalCase::getId));
        if (cases.isEmpty()) {
            return List.of();
        }
        Map<Long, BizKbLib> libMap = libMapper.selectList(new LambdaQueryWrapper<BizKbLib>())
                .stream().collect(Collectors.toMap(BizKbLib::getId, Function.identity()));
        List<Long> docIds = cases.stream().map(BizRagEvalCase::getExpectedDocId)
                .filter(id -> id != null).distinct().toList();
        Map<Long, BizKbDoc> docMap = docIds.isEmpty() ? Map.of()
                : docMapper.selectBatchIds(docIds).stream()
                .collect(Collectors.toMap(BizKbDoc::getId, Function.identity()));
        List<RagEvalCaseVO> result = new ArrayList<>();
        for (BizRagEvalCase item : cases) {
            RagEvalCaseVO vo = new RagEvalCaseVO();
            vo.setId(item.getId());
            vo.setLibId(item.getLibId());
            BizKbLib lib = item.getLibId() == null ? null : libMap.get(item.getLibId());
            vo.setLibName(lib == null ? "全部知识库" : lib.getName());
            vo.setQuestion(item.getQuestion());
            vo.setExpectedKeywords(item.getExpectedKeywords());
            vo.setExpectedDocId(item.getExpectedDocId());
            BizKbDoc doc = item.getExpectedDocId() == null ? null : docMap.get(item.getExpectedDocId());
            vo.setExpectedDocName(doc == null ? null : doc.getDocName());
            vo.setTopK(item.getTopK());
            vo.setStatus(item.getStatus());
            vo.setRemark(item.getRemark());
            vo.setCreateTime(item.getCreateTime());
            vo.setUpdateTime(item.getUpdateTime());
            result.add(vo);
        }
        return result;
    }

    @Transactional
    @Override
    public RagEvalCaseVO saveCase(Long id, RagEvalCaseRequest request) {
        BizRagEvalCase entity;
        if (id == null) {
            entity = new BizRagEvalCase();
            entity.setCreateTime(LocalDateTime.now());
        } else {
            entity = caseMapper.selectById(id);
            if (entity == null) {
                throw new BizException("评测问题不存在");
            }
        }
        String question = request.getQuestion() == null ? "" : request.getQuestion().trim();
        if (question.isEmpty()) {
            throw new BizException("请输入评测问题");
        }
        String keywords = normalizeKeywords(request.getExpectedKeywords());
        if (request.getLibId() != null && libMapper.selectById(request.getLibId()) == null) {
            throw new BizException("检索范围知识库不存在");
        }
        if (request.getExpectedDocId() != null) {
            BizKbDoc doc = docMapper.selectById(request.getExpectedDocId());
            if (doc == null) {
                throw new BizException("标准出处文档不存在");
            }
            if (request.getLibId() != null && !request.getLibId().equals(doc.getLibId())) {
                throw new BizException("标准出处文档不属于所选知识库");
            }
        }
        String status = request.getStatus() == null || request.getStatus().isBlank()
                ? BizRagEvalCase.STATUS_ENABLED : request.getStatus().trim();
        if (!CASE_STATUS.contains(status)) {
            throw new BizException("评测问题状态不合法");
        }
        entity.setLibId(request.getLibId());
        entity.setQuestion(question);
        entity.setExpectedKeywords(keywords);
        entity.setExpectedDocId(request.getExpectedDocId());
        entity.setTopK(normalizeTopK(request.getTopK()));
        entity.setStatus(status);
        entity.setRemark(request.getRemark());
        entity.setUpdateTime(LocalDateTime.now());
        if (id == null) {
            caseMapper.insert(entity);
        } else {
            caseMapper.updateById(entity);
        }
        RagEvalCaseVO vo = new RagEvalCaseVO();
        vo.setId(entity.getId());
        vo.setLibId(entity.getLibId());
        BizKbLib lib = entity.getLibId() == null ? null : libMapper.selectById(entity.getLibId());
        vo.setLibName(lib == null ? "全部知识库" : lib.getName());
        vo.setQuestion(entity.getQuestion());
        vo.setExpectedKeywords(entity.getExpectedKeywords());
        vo.setExpectedDocId(entity.getExpectedDocId());
        BizKbDoc doc = entity.getExpectedDocId() == null ? null : docMapper.selectById(entity.getExpectedDocId());
        vo.setExpectedDocName(doc == null ? null : doc.getDocName());
        vo.setTopK(entity.getTopK());
        vo.setStatus(entity.getStatus());
        vo.setRemark(entity.getRemark());
        vo.setCreateTime(entity.getCreateTime());
        vo.setUpdateTime(entity.getUpdateTime());
        return vo;
    }

    @Transactional
    @Override
    public void deleteCase(Long id) {
        BizRagEvalCase entity = caseMapper.selectById(id);
        if (entity == null) {
            throw new BizException("评测问题不存在");
        }
        caseMapper.deleteById(id);
    }

    @Transactional
    @Override
    public BizRagEvalBatch run(RagEvalRunRequest request, String operator) {
        Long libId = request == null ? null : request.getLibId();
        Integer requestTopK = request == null ? null : request.getTopK();
        if (libId != null && libMapper.selectById(libId) == null) {
            throw new BizException("检索范围知识库不存在");
        }
        List<BizRagEvalCase> cases = caseMapper.selectList(new LambdaQueryWrapper<BizRagEvalCase>()
                        .eq(BizRagEvalCase::getStatus, BizRagEvalCase.STATUS_ENABLED)
                        .orderByAsc(BizRagEvalCase::getId))
                .stream()
                .filter(item -> libId == null || item.getLibId() == null || libId.equals(item.getLibId()))
                .toList();
        if (cases.isEmpty()) {
            throw new BizException("请先维护启用的评测问题集");
        }
        if (cases.size() > MAX_CASES_PER_RUN) {
            throw new BizException("单次评测最多 " + MAX_CASES_PER_RUN + " 题，请先停用部分问题");
        }
        LocalDateTime now = LocalDateTime.now();
        String batchNo = "RAG-" + now.format(BATCH_FORMAT);
        int topK = normalizeTopK(requestTopK);
        int hitCount = 0;
        int totalLatency = 0;
        int citationCaseCount = 0;
        double recallSum = 0;
        double citationSum = 0;
        String retrievalMethod = null;
        List<BizRagEvalDetail> details = new ArrayList<>();
        for (BizRagEvalCase item : cases) {
            int caseTopK = item.getTopK() == null ? topK : normalizeTopK(item.getTopK());
            Long caseLibId = item.getLibId() != null ? item.getLibId() : libId;
            long begin = System.currentTimeMillis();
            List<KbSearchResultVO> results = kbService.search(item.getQuestion(), caseLibId, caseTopK);
            int latency = (int) (System.currentTimeMillis() - begin);
            totalLatency += latency;

            List<String> keywords = splitKeywords(item.getExpectedKeywords());
            int covered = 0;
            for (String keyword : keywords) {
                boolean matched = results.stream().anyMatch(result -> contains(result.getContent(), keyword));
                if (matched) {
                    covered++;
                }
            }
            Long expectedDocId = item.getExpectedDocId();
            boolean hit = false;
            int expectedCited = 0;
            for (KbSearchResultVO result : results) {
                boolean contentHit = keywords.stream().anyMatch(keyword -> contains(result.getContent(), keyword));
                boolean docMatched = expectedDocId == null || expectedDocId.equals(result.getDocId());
                if (contentHit && docMatched) {
                    hit = true;
                    if (expectedDocId != null) {
                        expectedCited++;
                    }
                }
                if (retrievalMethod == null && result.getMethod() != null) {
                    retrievalMethod = result.getMethod();
                }
            }
            double recall = keywords.isEmpty() ? 0 : (double) covered / keywords.size();
            recallSum += recall;
            if (hit) {
                hitCount++;
            }
            Integer citationOk = null;
            if (expectedDocId != null) {
                citationCaseCount++;
                citationSum += results.isEmpty() ? 0 : (double) expectedCited / results.size();
                citationOk = expectedCited > 0 ? 1 : 0;
            }

            BizRagEvalDetail detail = new BizRagEvalDetail();
            detail.setCaseId(item.getId());
            detail.setQuestion(item.getQuestion());
            detail.setExpectedKeywords(item.getExpectedKeywords());
            detail.setTopK(caseTopK);
            detail.setHit(hit ? 1 : 0);
            detail.setHitKeywords(covered);
            detail.setKeywordTotal(keywords.size());
            detail.setRecallRate(rate(recall));
            detail.setCitationOk(citationOk);
            detail.setCitedCount(results.size());
            detail.setExpectedCited(expectedCited);
            if (!results.isEmpty()) {
                KbSearchResultVO top = results.get(0);
                detail.setTopDocName(top.getDocName());
                detail.setTopSection(top.getSection());
                detail.setTopScore(top.getScore() == null ? null
                        : BigDecimal.valueOf(top.getScore()).setScale(4, RoundingMode.HALF_UP));
            }
            detail.setLatencyMs(latency);
            detail.setCreateTime(now);
            details.add(detail);
        }

        BizRagEvalBatch batch = new BizRagEvalBatch();
        batch.setBatchNo(batchNo);
        batch.setLibId(libId);
        batch.setTopK(topK);
        batch.setCaseTotal(cases.size());
        batch.setHitCount(hitCount);
        batch.setMissCount(cases.size() - hitCount);
        batch.setHitRate(rate((double) hitCount / cases.size()));
        batch.setRecallRate(rate(recallSum / cases.size()));
        batch.setCitationAccuracy(citationCaseCount == 0 ? null : rate(citationSum / citationCaseCount));
        batch.setCitationCaseCount(citationCaseCount);
        batch.setRetrievalMethod(retrievalMethod);
        batch.setAvgLatencyMs(totalLatency / cases.size());
        batch.setOperator(operator);
        batch.setCreateTime(now);
        batch.setFinishTime(LocalDateTime.now());
        batchMapper.insert(batch);
        for (BizRagEvalDetail detail : details) {
            detail.setBatchId(batch.getId());
            detailMapper.insert(detail);
        }
        return batch;
    }

    @Override
    public List<BizRagEvalBatch> batches() {
        return batchMapper.selectList(new LambdaQueryWrapper<BizRagEvalBatch>()
                .orderByDesc(BizRagEvalBatch::getCreateTime)
                .orderByDesc(BizRagEvalBatch::getId)
                .last("limit " + RECENT_BATCH_LIMIT));
    }

    @Override
    public RagEvalBoardVO board(Integer limit, Long libId) {
        int window = limit == null ? DEFAULT_BOARD_LIMIT : Math.min(Math.max(limit, 1), MAX_BOARD_LIMIT);
        if (libId != null && libMapper.selectById(libId) == null) {
            throw new BizException("检索范围知识库不存在");
        }
        List<BizRagEvalBatch> rows = batchMapper.selectList(new LambdaQueryWrapper<BizRagEvalBatch>()
                .eq(libId != null, BizRagEvalBatch::getLibId, libId)
                .orderByDesc(BizRagEvalBatch::getCreateTime)
                .orderByDesc(BizRagEvalBatch::getId)
                .last("limit " + window));
        Map<Long, BizKbLib> libMap = libMap(rows);
        List<RagEvalBoardVO.BatchMetric> metrics = new ArrayList<>();
        for (BizRagEvalBatch row : rows) {
            metrics.add(metric(row, libMap));
        }
        RagEvalBoardVO vo = new RagEvalBoardVO();
        vo.setLimit(window);
        vo.setGeneratedAt(LocalDateTime.now().format(DATE_TIME));
        vo.setLatest(metrics.isEmpty() ? null : metrics.get(0));
        List<RagEvalBoardVO.BatchMetric> trend = new ArrayList<>(metrics);
        Collections.reverse(trend);
        vo.setTrend(trend);

        Map<String, List<RagEvalBoardVO.BatchMetric>> libGroups = new LinkedHashMap<>();
        Map<String, String> libNames = new LinkedHashMap<>();
        Map<String, List<RagEvalBoardVO.BatchMetric>> methodGroups = new LinkedHashMap<>();
        Map<String, String> methodNames = new LinkedHashMap<>();
        for (RagEvalBoardVO.BatchMetric item : trend) {
            String libKey = item.getLibId() == null ? "ALL" : String.valueOf(item.getLibId());
            libGroups.computeIfAbsent(libKey, key -> new ArrayList<>()).add(item);
            libNames.put(libKey, item.getLibName());
            String methodKey = item.getRetrievalMethod() == null ? "NONE" : item.getRetrievalMethod();
            methodGroups.computeIfAbsent(methodKey, key -> new ArrayList<>()).add(item);
            methodNames.put(methodKey, item.getRetrievalMethodName());
        }
        libGroups.forEach((key, value) -> vo.getByLib().add(aggregate(key, libNames.get(key), value)));
        methodGroups.forEach((key, value) -> vo.getByMethod().add(aggregate(key, methodNames.get(key), value)));
        return vo;
    }

    @Override
    public RagEvalCompareVO compare(Long baseId, Long targetId) {
        if (baseId == null || targetId == null) {
            throw new BizException("请选择两个评测批次进行对比");
        }
        if (baseId.equals(targetId)) {
            throw new BizException("请选择不同的批次进行对比");
        }
        BizRagEvalBatch baseBatch = batch(baseId);
        BizRagEvalBatch targetBatch = batch(targetId);
        Map<Long, BizKbLib> libMap = libMap(List.of(baseBatch, targetBatch));
        RagEvalBoardVO.BatchMetric base = metric(baseBatch, libMap);
        RagEvalBoardVO.BatchMetric target = metric(targetBatch, libMap);

        RagEvalCompareVO vo = new RagEvalCompareVO();
        vo.setBase(base);
        vo.setTarget(target);
        RagEvalCompareVO.Delta delta = new RagEvalCompareVO.Delta();
        delta.setHitRate(diffRate(target.getHitRate(), base.getHitRate()));
        delta.setRecallRate(diffRate(target.getRecallRate(), base.getRecallRate()));
        delta.setCitationAccuracy(diffRate(target.getCitationAccuracy(), base.getCitationAccuracy()));
        delta.setAvgLatencyMs(target.getAvgLatencyMs() - base.getAvgLatencyMs());
        delta.setCaseTotal(target.getCaseTotal() - base.getCaseTotal());
        vo.setDelta(delta);

        if (!Objects.equals(baseBatch.getLibId(), targetBatch.getLibId())) {
            vo.getWarnings().add("两次批次的检索范围不同，指标不可直接比较");
        }
        if (!Objects.equals(baseBatch.getTopK(), targetBatch.getTopK())) {
            vo.getWarnings().add("两次批次的召回条数不同，指标不可直接比较");
        }

        Map<String, BizRagEvalDetail> baseIndex = indexDetails(detailsOf(baseId));
        Map<String, BizRagEvalDetail> targetIndex = indexDetails(detailsOf(targetId));
        int common = 0;
        int newlyHit = 0;
        int newlyMiss = 0;
        int improved = 0;
        int declined = 0;
        int stillMiss = 0;
        int same = 0;
        int onlyInBase = 0;
        int onlyInTarget = 0;
        for (Map.Entry<String, BizRagEvalDetail> entry : baseIndex.entrySet()) {
            BizRagEvalDetail baseDetail = entry.getValue();
            BizRagEvalDetail targetDetail = targetIndex.get(entry.getKey());
            RagEvalCompareVO.CaseChange item = new RagEvalCompareVO.CaseChange();
            item.setQuestion(baseDetail.getQuestion());
            item.setBaseHit(baseDetail.getHit());
            item.setBaseRecall(baseDetail.getRecallRate());
            item.setBaseCitationOk(baseDetail.getCitationOk());
            if (targetDetail == null) {
                item.setChange("REMOVED");
                onlyInBase++;
                vo.getItems().add(item);
                continue;
            }
            common++;
            item.setTargetHit(targetDetail.getHit());
            item.setTargetRecall(targetDetail.getRecallRate());
            item.setTargetCitationOk(targetDetail.getCitationOk());
            item.setChange(classify(item.getBaseHit(), item.getTargetHit(),
                    item.getBaseRecall(), item.getTargetRecall()));
            switch (item.getChange()) {
                case "NEWLY_HIT" -> newlyHit++;
                case "NEWLY_MISS" -> newlyMiss++;
                case "IMPROVED" -> improved++;
                case "DECLINED" -> declined++;
                case "STILL_MISS" -> stillMiss++;
                default -> same++;
            }
            vo.getItems().add(item);
        }
        for (Map.Entry<String, BizRagEvalDetail> entry : targetIndex.entrySet()) {
            if (baseIndex.containsKey(entry.getKey())) {
                continue;
            }
            BizRagEvalDetail targetDetail = entry.getValue();
            RagEvalCompareVO.CaseChange item = new RagEvalCompareVO.CaseChange();
            item.setQuestion(targetDetail.getQuestion());
            item.setTargetHit(targetDetail.getHit());
            item.setTargetRecall(targetDetail.getRecallRate());
            item.setTargetCitationOk(targetDetail.getCitationOk());
            item.setChange("ADDED");
            onlyInTarget++;
            vo.getItems().add(item);
        }
        RagEvalCompareVO.Counts counts = vo.getCounts();
        counts.setCommon(common);
        counts.setNewlyHit(newlyHit);
        counts.setNewlyMiss(newlyMiss);
        counts.setImproved(improved);
        counts.setDeclined(declined);
        counts.setStillMiss(stillMiss);
        counts.setSame(same);
        counts.setOnlyInBase(onlyInBase);
        counts.setOnlyInTarget(onlyInTarget);
        vo.getItems().sort((left, right) -> Integer.compare(
                changeOrder(left.getChange()), changeOrder(right.getChange())));
        return vo;
    }

    @Override
    public BizRagEvalBatch batch(Long id) {
        BizRagEvalBatch batch = batchMapper.selectById(id);
        if (batch == null) {
            throw new BizException("评测批次不存在");
        }
        return batch;
    }

    @Override
    public List<BizRagEvalDetail> details(Long batchId) {
        batch(batchId);
        return detailMapper.selectList(new LambdaQueryWrapper<BizRagEvalDetail>()
                .eq(BizRagEvalDetail::getBatchId, batchId)
                .orderByAsc(BizRagEvalDetail::getId));
    }

    @Override
    public byte[] exportCsv(Long batchId) {
        BizRagEvalBatch batch = batch(batchId);
        List<BizRagEvalDetail> details = details(batchId);
        String libName = "全部知识库";
        if (batch.getLibId() != null) {
            BizKbLib lib = libMapper.selectById(batch.getLibId());
            libName = lib == null ? "—" : lib.getName();
        }
        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("评测批次,").append(batch.getBatchNo()).append('\n');
        csv.append("检索范围,").append(cell(libName)).append('\n');
        csv.append("召回条数,").append(batch.getTopK()).append('\n');
        csv.append("检索方式,").append(batch.getRetrievalMethod() == null ? "—" : batch.getRetrievalMethod()).append('\n');
        csv.append("参与题数,命中题数,未命中题数,命中率,召回率,引用准确率,引用参与题数,平均耗时(ms),操作人,评测时间\n");
        csv.append(batch.getCaseTotal()).append(',')
                .append(batch.getHitCount()).append(',')
                .append(batch.getMissCount()).append(',')
                .append(batch.getHitRate() == null ? "" : batch.getHitRate().toPlainString()).append(',')
                .append(batch.getRecallRate() == null ? "" : batch.getRecallRate().toPlainString()).append(',')
                .append(batch.getCitationAccuracy() == null ? "—" : batch.getCitationAccuracy().toPlainString()).append(',')
                .append(batch.getCitationCaseCount()).append(',')
                .append(batch.getAvgLatencyMs()).append(',')
                .append(cell(batch.getOperator())).append(',')
                .append(batch.getCreateTime() == null ? "" : batch.getCreateTime().toString().replace('T', ' '))
                .append('\n');
        csv.append('\n');
        csv.append("问题,期望要点,是否命中,覆盖要点数,要点总数,召回率,是否命中标准出处,结果条数,出处命中条数,首条文档,首条章节,首条得分,耗时(ms)\n");
        for (BizRagEvalDetail detail : details) {
            csv.append(cell(detail.getQuestion())).append(',')
                    .append(cell(detail.getExpectedKeywords())).append(',')
                    .append(detail.getHit() != null && detail.getHit() == 1 ? "是" : "否").append(',')
                    .append(detail.getHitKeywords()).append(',')
                    .append(detail.getKeywordTotal()).append(',')
                    .append(detail.getRecallRate() == null ? "" : detail.getRecallRate().toPlainString()).append(',')
                    .append(detail.getCitationOk() == null ? "未配置" : (detail.getCitationOk() == 1 ? "是" : "否")).append(',')
                    .append(detail.getCitedCount()).append(',')
                    .append(detail.getExpectedCited()).append(',')
                    .append(cell(detail.getTopDocName())).append(',')
                    .append(cell(detail.getTopSection())).append(',')
                    .append(detail.getTopScore() == null ? "" : detail.getTopScore().toPlainString()).append(',')
                    .append(detail.getLatencyMs()).append('\n');
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private List<BizRagEvalDetail> detailsOf(Long batchId) {
        return detailMapper.selectList(new LambdaQueryWrapper<BizRagEvalDetail>()
                .eq(BizRagEvalDetail::getBatchId, batchId)
                .orderByAsc(BizRagEvalDetail::getId));
    }

    private Map<Long, BizKbLib> libMap(List<BizRagEvalBatch> batches) {
        List<Long> ids = batches.stream().map(BizRagEvalBatch::getLibId)
                .filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return libMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(BizKbLib::getId, Function.identity()));
    }

    private RagEvalBoardVO.BatchMetric metric(BizRagEvalBatch batch, Map<Long, BizKbLib> libMap) {
        RagEvalBoardVO.BatchMetric metric = new RagEvalBoardVO.BatchMetric();
        metric.setId(batch.getId());
        metric.setBatchNo(batch.getBatchNo());
        metric.setCreateTime(batch.getCreateTime());
        metric.setLibId(batch.getLibId());
        BizKbLib lib = batch.getLibId() == null ? null : libMap.get(batch.getLibId());
        metric.setLibName(batch.getLibId() == null ? "全部知识库" : (lib == null ? "—" : lib.getName()));
        metric.setTopK(batch.getTopK());
        metric.setCaseTotal(batch.getCaseTotal());
        metric.setHitCount(batch.getHitCount());
        metric.setMissCount(batch.getMissCount());
        metric.setHitRate(batch.getHitRate());
        metric.setRecallRate(batch.getRecallRate());
        metric.setCitationAccuracy(batch.getCitationAccuracy());
        metric.setCitationCaseCount(batch.getCitationCaseCount());
        metric.setRetrievalMethod(batch.getRetrievalMethod());
        metric.setRetrievalMethodName(methodName(batch.getRetrievalMethod()));
        metric.setAvgLatencyMs(batch.getAvgLatencyMs());
        return metric;
    }

    private String methodName(String method) {
        if (method == null || method.isBlank()) {
            return "未记录";
        }
        return switch (method) {
            case "HYBRID" -> "混合检索";
            case "KEYWORD" -> "关键词检索";
            default -> method;
        };
    }

    /** 维度聚合口径为批次均值，引用准确率只计入有标准出处的批次 */
    private RagEvalBoardVO.Aggregate aggregate(String key, String name,
                                               List<RagEvalBoardVO.BatchMetric> rows) {
        RagEvalBoardVO.Aggregate aggregate = new RagEvalBoardVO.Aggregate();
        aggregate.setKey(key);
        aggregate.setName(name == null ? key : name);
        aggregate.setBatchCount(rows.size());
        int caseSum = 0;
        int hitSum = 0;
        int latencySum = 0;
        double hitRateSum = 0;
        double recallRateSum = 0;
        double citationSum = 0;
        int citationBatches = 0;
        for (RagEvalBoardVO.BatchMetric row : rows) {
            caseSum += nz(row.getCaseTotal());
            hitSum += nz(row.getHitCount());
            latencySum += nz(row.getAvgLatencyMs());
            hitRateSum += d(row.getHitRate());
            recallRateSum += d(row.getRecallRate());
            if (row.getCitationAccuracy() != null) {
                citationSum += d(row.getCitationAccuracy());
                citationBatches++;
            }
        }
        aggregate.setCaseTotal(caseSum);
        aggregate.setHitCount(hitSum);
        aggregate.setHitRate(rate(hitRateSum / rows.size()));
        aggregate.setRecallRate(rate(recallRateSum / rows.size()));
        aggregate.setCitationAccuracy(citationBatches == 0 ? null : rate(citationSum / citationBatches));
        aggregate.setCitationBatchCount(citationBatches);
        aggregate.setAvgLatencyMs(Math.round((float) latencySum / rows.size()));
        return aggregate;
    }

    private Map<String, BizRagEvalDetail> indexDetails(List<BizRagEvalDetail> details) {
        Map<String, BizRagEvalDetail> index = new LinkedHashMap<>();
        for (BizRagEvalDetail detail : details) {
            String key = detail.getCaseId() != null ? "C" + detail.getCaseId() : "Q" + detail.getQuestion();
            index.putIfAbsent(key, detail);
        }
        return index;
    }

    private String classify(Integer baseHit, Integer targetHit, BigDecimal baseRecall, BigDecimal targetRecall) {
        boolean baseMiss = baseHit == null || baseHit == 0;
        boolean targetMiss = targetHit == null || targetHit == 0;
        if (baseMiss && !targetMiss) {
            return "NEWLY_HIT";
        }
        if (!baseMiss && targetMiss) {
            return "NEWLY_MISS";
        }
        double diff = d(targetRecall) - d(baseRecall);
        if (diff > 0.00005) {
            return "IMPROVED";
        }
        if (diff < -0.00005) {
            return "DECLINED";
        }
        return baseMiss ? "STILL_MISS" : "SAME";
    }

    private int changeOrder(String change) {
        if (change == null) {
            return 9;
        }
        return switch (change) {
            case "NEWLY_MISS" -> 0;
            case "DECLINED" -> 1;
            case "STILL_MISS" -> 2;
            case "NEWLY_HIT" -> 3;
            case "IMPROVED" -> 4;
            case "ADDED" -> 5;
            case "REMOVED" -> 6;
            default -> 7;
        };
    }

    private BigDecimal diffRate(BigDecimal target, BigDecimal base) {
        if (target == null || base == null) {
            return null;
        }
        return target.subtract(base).setScale(4, RoundingMode.HALF_UP);
    }

    private int nz(Integer value) {
        return value == null ? 0 : value;
    }

    private double d(BigDecimal value) {
        return value == null ? 0 : value.doubleValue();
    }

    private String normalizeKeywords(String raw) {
        List<String> keywords = splitKeywords(raw);
        if (keywords.isEmpty()) {
            throw new BizException("期望要点至少填写 1 个，多个用 | 分隔");
        }
        String normalized = String.join("|", keywords.stream().distinct().toList());
        if (normalized.length() > MAX_KEYWORDS_CHARS) {
            throw new BizException("期望要点不能超过 " + MAX_KEYWORDS_CHARS + " 字");
        }
        return normalized;
    }

    private List<String> splitKeywords(String raw) {
        if (raw == null) {
            return List.of();
        }
        return Arrays.stream(raw.split("[|｜]"))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .toList();
    }

    private int normalizeTopK(Integer topK) {
        if (topK == null) {
            return DEFAULT_TOP_K;
        }
        return Math.min(Math.max(topK, 1), MAX_TOP_K);
    }

    private boolean contains(String text, String keyword) {
        return text != null && !keyword.isEmpty() && text.contains(keyword);
    }

    private BigDecimal rate(double value) {
        double clamped = Math.max(0, Math.min(1, value));
        return BigDecimal.valueOf(clamped).setScale(4, RoundingMode.HALF_UP);
    }

    private String cell(String value) {
        if (value == null) {
            return "";
        }
        String text = value.replace("\"", "\"\"");
        return text.contains(",") || text.contains("\n") ? "\"" + text + "\"" : text;
    }
}
