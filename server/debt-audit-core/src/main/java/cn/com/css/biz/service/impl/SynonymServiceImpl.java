package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.IndicatorOptionVO;
import cn.com.css.biz.dto.SynonymSaveRequest;
import cn.com.css.biz.dto.SynonymTrialVO;
import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.entity.BizIndicatorSynonym;
import cn.com.css.biz.entity.BizIndicatorSynonymWord;
import cn.com.css.biz.mapper.BizIndicatorMapper;
import cn.com.css.biz.mapper.BizIndicatorSynonymMapper;
import cn.com.css.biz.mapper.BizIndicatorSynonymWordMapper;
import cn.com.css.biz.service.SynonymService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * {@link SynonymService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class SynonymServiceImpl implements SynonymService {

    private static final String DEFAULT_SCOPE = "指标提取,规则判定";

    private final BizIndicatorMapper indicatorMapper;
    private final BizIndicatorSynonymMapper synonymMapper;
    private final BizIndicatorSynonymWordMapper wordMapper;

    @Override
    public PageResult<BizIndicatorSynonym> page(PageQuery query, String keyword, String indicatorName,
                                                String indicatorCode, String word, String status) {
        String nameFilter = trimToNull(indicatorName);
        String codeFilter = trimToNull(indicatorCode);
        String wordFilter = trimToNull(word);

        LambdaQueryWrapper<BizIndicatorSynonym> wrapper = new LambdaQueryWrapper<BizIndicatorSynonym>()
                .like(nameFilter != null, BizIndicatorSynonym::getIndicatorName, nameFilter)
                .like(codeFilter != null, BizIndicatorSynonym::getIndicatorCode, codeFilter)
                .eq(hasText(status), BizIndicatorSynonym::getStatus, status)
                .orderByAsc(BizIndicatorSynonym::getIndicatorCode)
                .orderByAsc(BizIndicatorSynonym::getId);

        if (wordFilter != null) {
            List<Long> wordGroupIds = wordMapper.selectList(new LambdaQueryWrapper<BizIndicatorSynonymWord>()
                            .like(BizIndicatorSynonymWord::getWord, wordFilter))
                    .stream().map(BizIndicatorSynonymWord::getGroupId).distinct().toList();
            if (wordGroupIds.isEmpty()) {
                // 同义词条件无命中时直接收敛为空集，避免 IN 空集合在不同数据库下的语法差异。
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(BizIndicatorSynonym::getId, wordGroupIds);
            }
        }

        if (hasText(keyword)) {
            String normalizedKeyword = keyword.trim();
            List<Long> groupIds = wordMapper.selectList(new LambdaQueryWrapper<BizIndicatorSynonymWord>()
                            .like(BizIndicatorSynonymWord::getWord, normalizedKeyword))
                    .stream().map(BizIndicatorSynonymWord::getGroupId).distinct().toList();
            wrapper.and(w -> {
                w.like(BizIndicatorSynonym::getIndicatorName, normalizedKeyword)
                        .or().like(BizIndicatorSynonym::getIndicatorCode, normalizedKeyword);
                if (!groupIds.isEmpty()) {
                    w.or().in(BizIndicatorSynonym::getId, groupIds);
                }
            });
        }
        IPage<BizIndicatorSynonym> result = synonymMapper.selectPage(
                new Page<>(query.safePageNum(), query.safePageSize()), wrapper);
        fillWords(result.getRecords());
        return PageResult.of(result.getTotal(), result.getRecords());
    }

    @Override
    public Map<String, Long> stats() {
        List<BizIndicatorSynonym> all = synonymMapper.selectList(new LambdaQueryWrapper<>());
        Map<String, Long> stats = new LinkedHashMap<>();
        stats.put("total", (long) all.size());
        stats.put("enabled", all.stream()
                .filter(group -> BizIndicatorSynonym.STATUS_ENABLED.equals(group.getStatus())).count());
        stats.put("words", wordMapper.selectCount(new LambdaQueryWrapper<>()));
        return stats;
    }

    @Override
    public List<IndicatorOptionVO> availableIndicators() {
        List<BizIndicator> indicators = indicatorMapper.selectList(new LambdaQueryWrapper<BizIndicator>()
                .eq(BizIndicator::getLevel, 2)
                .orderByAsc(BizIndicator::getCode));
        Set<Long> savedIndicatorIds = synonymMapper
                .selectList(new LambdaQueryWrapper<BizIndicatorSynonym>()
                        .select(BizIndicatorSynonym::getIndicatorId))
                .stream()
                .map(BizIndicatorSynonym::getIndicatorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return indicators.stream()
                .filter(item -> !savedIndicatorIds.contains(item.getId()))
                .map(item -> {
                    IndicatorOptionVO vo = new IndicatorOptionVO();
                    vo.setId(item.getId());
                    vo.setCode(item.getCode());
                    vo.setName(item.getName());
                    vo.setCategory(item.getCategory());
                    return vo;
                })
                .toList();
    }

    @Transactional
    @Override
    public BizIndicatorSynonym create(SynonymSaveRequest request, String operator) {
        BizIndicator indicator = resolveIndicator(request.getIndicatorId());
        Long exists = synonymMapper.selectCount(new LambdaQueryWrapper<BizIndicatorSynonym>()
                .eq(BizIndicatorSynonym::getIndicatorId, indicator.getId()));
        if (exists != null && exists > 0) {
            throw new BizException("该指标已存在同义词组，请直接编辑");
        }
        BizIndicator category = indicatorMapper.selectById(indicator.getParentId());
        BizIndicatorSynonym group = new BizIndicatorSynonym();
        group.setIndicatorId(indicator.getId());
        group.setIndicatorCode(indicator.getCode());
        group.setIndicatorName(indicator.getName());
        group.setCategory(category == null ? null : category.getName());
        group.setStatus(hasText(request.getStatus()) ? request.getStatus() : BizIndicatorSynonym.STATUS_ENABLED);
        group.setScope(hasText(request.getScope()) ? request.getScope() : DEFAULT_SCOPE);
        group.setOperator(operator);
        group.setRemark(request.getRemark());
        group.setCreateTime(LocalDateTime.now());
        group.setUpdateTime(LocalDateTime.now());
        synonymMapper.insert(group);
        saveWords(group, normalizeWords(request.getWords(), indicator.getName()));
        return group;
    }

    @Transactional
    @Override
    public BizIndicatorSynonym update(Long id, SynonymSaveRequest request, String operator) {
        BizIndicatorSynonym group = get(id);
        BizIndicator indicator = resolveIndicator(request.getIndicatorId());
        Long exists = synonymMapper.selectCount(new LambdaQueryWrapper<BizIndicatorSynonym>()
                .eq(BizIndicatorSynonym::getIndicatorId, indicator.getId())
                .ne(BizIndicatorSynonym::getId, id));
        if (exists != null && exists > 0) {
            throw new BizException("该指标已存在同义词组");
        }
        BizIndicator category = indicatorMapper.selectById(indicator.getParentId());
        group.setIndicatorId(indicator.getId());
        group.setIndicatorCode(indicator.getCode());
        group.setIndicatorName(indicator.getName());
        group.setCategory(category == null ? null : category.getName());
        group.setStatus(hasText(request.getStatus()) ? request.getStatus() : group.getStatus());
        group.setScope(hasText(request.getScope()) ? request.getScope() : DEFAULT_SCOPE);
        group.setRemark(request.getRemark());
        group.setOperator(operator);
        group.setUpdateTime(LocalDateTime.now());
        synonymMapper.updateById(group);
        wordMapper.delete(new LambdaQueryWrapper<BizIndicatorSynonymWord>()
                .eq(BizIndicatorSynonymWord::getGroupId, id));
        saveWords(group, normalizeWords(request.getWords(), indicator.getName()));
        return group;
    }

    @Transactional
    @Override
    public BizIndicatorSynonym updateStatus(Long id, String status, String operator) {
        BizIndicatorSynonym group = get(id);
        group.setStatus(status);
        group.setOperator(operator);
        group.setUpdateTime(LocalDateTime.now());
        synonymMapper.updateById(group);
        return group;
    }

    @Transactional
    @Override
    public void delete(Long id) {
        get(id);
        wordMapper.delete(new LambdaQueryWrapper<BizIndicatorSynonymWord>()
                .eq(BizIndicatorSynonymWord::getGroupId, id));
        synonymMapper.deleteById(id);
    }

    @Override
    public SynonymTrialVO trial(String text) {
        if (!hasText(text)) {
            throw new BizException("请输入原文片段");
        }
        String normalized = normalize(text);
        SynonymTrialVO vo = new SynonymTrialVO();
        vo.setNormalized(normalized);
        List<BizIndicatorSynonym> groups = synonymMapper.selectList(new LambdaQueryWrapper<BizIndicatorSynonym>()
                .eq(BizIndicatorSynonym::getStatus, BizIndicatorSynonym.STATUS_ENABLED)
                .orderByAsc(BizIndicatorSynonym::getIndicatorCode));
        fillWords(groups);
        Map<Long, SynonymTrialVO.SynonymHitVO> best = new LinkedHashMap<>();
        for (BizIndicatorSynonym group : groups) {
            for (String word : group.getWords()) {
                String normalizedWord = normalize(word);
                if (normalizedWord.isEmpty()) {
                    continue;
                }
                int index = normalized.indexOf(normalizedWord);
                if (index < 0) {
                    continue;
                }
                SynonymTrialVO.SynonymHitVO current = best.get(group.getId());
                if (current == null || normalizedWord.length() > normalize(current.getWord()).length()) {
                    SynonymTrialVO.SynonymHitVO hit = new SynonymTrialVO.SynonymHitVO();
                    hit.setWord(word);
                    hit.setIndicatorCode(group.getIndicatorCode());
                    hit.setIndicatorName(group.getIndicatorName());
                    hit.setPosition(index + 1);
                    best.put(group.getId(), hit);
                }
            }
        }
        List<SynonymTrialVO.SynonymHitVO> hits = new ArrayList<>(best.values());
        hits.sort(Comparator.comparing(SynonymTrialVO.SynonymHitVO::getPosition));
        vo.setHits(hits);
        vo.setMatched(!hits.isEmpty());
        vo.setMessage(hits.isEmpty()
                ? "未命中任何启用的同义词组：该字段将判为「未取到」，不参与规则判定。"
                : "已归一 " + hits.size() + " 个指标，可直接用于跨文档比对。");
        return vo;
    }

    private void saveWords(BizIndicatorSynonym group, List<String> words) {
        for (int i = 0; i < words.size(); i++) {
            BizIndicatorSynonymWord word = new BizIndicatorSynonymWord();
            word.setGroupId(group.getId());
            word.setWord(words.get(i));
            word.setSortNo(i + 1);
            word.setCreateTime(LocalDateTime.now());
            wordMapper.insert(word);
        }
        group.setWordCount(words.size());
        synonymMapper.updateById(group);
    }

    /**
     * 词条去重并保证包含指标本名（本名始终排在第一位）。
     */
    private List<String> normalizeWords(List<String> words, String indicatorName) {
        List<String> result = new ArrayList<>();
        Map<String, String> seen = new LinkedHashMap<>();
        if (words != null) {
            for (String word : words) {
                if (!hasText(word)) {
                    continue;
                }
                String trimmed = word.trim();
                String key = normalize(trimmed);
                if (!seen.containsKey(key)) {
                    seen.put(key, trimmed);
                }
            }
        }
        if (!seen.containsKey(normalize(indicatorName))) {
            result.add(indicatorName);
        }
        result.addAll(seen.values());
        return result;
    }

    private void fillWords(List<BizIndicatorSynonym> groups) {
        if (groups == null || groups.isEmpty()) {
            return;
        }
        List<Long> ids = groups.stream().map(BizIndicatorSynonym::getId).toList();
        List<BizIndicatorSynonymWord> words = wordMapper.selectList(new LambdaQueryWrapper<BizIndicatorSynonymWord>()
                .in(BizIndicatorSynonymWord::getGroupId, ids)
                .orderByAsc(BizIndicatorSynonymWord::getSortNo)
                .orderByAsc(BizIndicatorSynonymWord::getId));
        for (BizIndicatorSynonym group : groups) {
            List<String> items = words.stream()
                    .filter(word -> group.getId().equals(word.getGroupId()))
                    .map(BizIndicatorSynonymWord::getWord)
                    .toList();
            group.setWords(items);
            group.setWordCount(items.size());
        }
    }

    private BizIndicatorSynonym get(Long id) {
        BizIndicatorSynonym group = synonymMapper.selectById(id);
        if (group == null) {
            throw new BizException("同义词组不存在或已删除");
        }
        return group;
    }

    private BizIndicator resolveIndicator(Long indicatorId) {
        BizIndicator indicator = indicatorMapper.selectById(indicatorId);
        if (indicator == null || indicator.getLevel() == null || indicator.getLevel() != 2) {
            throw new BizException("请选择指标库中已定义的末级指标");
        }
        return indicator;
    }

    private String normalize(String value) {
        return value == null ? "" : value.replaceAll("[\\s\\u3000]", "")
                .replace('（', '(').replace('）', ')')
                .replace('：', ':').replace('，', ',')
                .toLowerCase();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
