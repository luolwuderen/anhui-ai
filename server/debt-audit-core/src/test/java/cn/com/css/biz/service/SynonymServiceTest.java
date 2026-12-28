package cn.com.css.biz.service;

import cn.com.css.biz.dto.SynonymSaveRequest;
import cn.com.css.biz.dto.SynonymTrialVO;
import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.entity.BizIndicatorSynonym;
import cn.com.css.biz.entity.BizIndicatorSynonymWord;
import cn.com.css.biz.mapper.BizIndicatorMapper;
import cn.com.css.biz.mapper.BizIndicatorSynonymMapper;
import cn.com.css.biz.mapper.BizIndicatorSynonymWordMapper;
import cn.com.css.biz.service.impl.SynonymServiceImpl;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

@ExtendWith(MockitoExtension.class)
class SynonymServiceTest {

    @Mock
    private BizIndicatorMapper indicatorMapper;
    @Mock
    private BizIndicatorSynonymMapper synonymMapper;
    @Mock
    private BizIndicatorSynonymWordMapper wordMapper;

    private SynonymService service;

    @BeforeEach
    void setUp() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, BizIndicatorSynonym.class);
        TableInfoHelper.initTableInfo(assistant, BizIndicator.class);
        service = new SynonymServiceImpl(indicatorMapper, synonymMapper, wordMapper);
    }

    @Test
    @DisplayName("分页查询回填同义词词条")
    void shouldPageWithWords() {
        BizIndicatorSynonym group = group(1L, 11L, "IMPL-A04", "项目总投资");
        Page<BizIndicatorSynonym> page = new Page<>(1, 10);
        page.setRecords(List.of(group));
        page.setTotal(1);
        when(synonymMapper.selectPage(any(), any())).thenReturn(page);
        BizIndicatorSynonymWord word = new BizIndicatorSynonymWord();
        word.setGroupId(1L);
        word.setWord("总投资");
        when(wordMapper.selectList(any())).thenReturn(List.of(word));

        PageResult<BizIndicatorSynonym> result = service.page(new PageQuery(), null, null, null, null, null);

        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getRecords().get(0).getWords()).containsExactly("总投资");
        assertThat(result.getRecords().get(0).getWordCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("同义词条件无命中时查询条件收敛为空集")
    @SuppressWarnings("rawtypes")
    void shouldApplyImpossibleConditionWhenWordMisses() {
        Page<BizIndicatorSynonym> page = new Page<>(1, 10);
        page.setRecords(List.of());
        page.setTotal(0);
        when(synonymMapper.selectPage(any(), any())).thenReturn(page);

        service.page(new PageQuery(), null, null, null, "不存在的同义词", null);

        org.mockito.ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper> captor =
                org.mockito.ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper.class);
        verify(synonymMapper).selectPage(any(), captor.capture());
        assertThat(captor.getValue().getSqlSegment()).contains("1 = 0");
    }

    @Test
    @DisplayName("候选指标过滤掉已经保存过同义词组的指标")
    void shouldExcludeIndicatorsWithSynonymGroup() {
        BizIndicator available = new BizIndicator();
        available.setId(13L);
        available.setLevel(2);
        available.setCode("IMPL-006");
        available.setName("项目收入描述");
        when(indicatorMapper.selectList(any())).thenReturn(List.of(indicator(), available));
        when(synonymMapper.selectList(any()))
                .thenReturn(List.of(group(1L, 11L, "IMPL-A04", "项目总投资")));

        List<cn.com.css.biz.dto.IndicatorOptionVO> options = service.availableIndicators();

        assertThat(options).hasSize(1);
        assertThat(options.get(0).getId()).isEqualTo(13L);
        assertThat(options.get(0).getCode()).isEqualTo("IMPL-006");
    }

    @Test
    @DisplayName("新增词组自动补充指标本名并去重")
    void shouldCreateWithIndicatorName() {
        BizIndicator indicator = indicator();
        when(indicatorMapper.selectById(11L)).thenReturn(indicator);
        when(indicatorMapper.selectById(1L)).thenReturn(category());
        when(synonymMapper.selectCount(any())).thenReturn(0L);
        SynonymSaveRequest request = new SynonymSaveRequest();
        request.setIndicatorId(11L);
        request.setWords(List.of("总投资", "项目总投资", "总投资额"));

        BizIndicatorSynonym created = service.create(request, "李晨霞");

        assertThat(created.getIndicatorCode()).isEqualTo("IMPL-A04");
        assertThat(created.getCategory()).isEqualTo("实施方案指标");
        assertThat(created.getWordCount()).isEqualTo(3);
        verify(synonymMapper).insert(created);
        verify(wordMapper, org.mockito.Mockito.times(3)).insert(any(BizIndicatorSynonymWord.class));
    }

    @Test
    @DisplayName("同一指标重复建组时拒绝")
    void shouldRejectDuplicateGroup() {
        when(indicatorMapper.selectById(11L)).thenReturn(indicator());
        when(synonymMapper.selectCount(any())).thenReturn(1L);
        SynonymSaveRequest request = new SynonymSaveRequest();
        request.setIndicatorId(11L);
        request.setWords(List.of("项目总投资"));

        assertThatThrownBy(() -> service.create(request, "李晨霞"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已存在同义词组");
    }

    @Test
    @DisplayName("同义词试算按最长词条命中并按位置排序")
    void shouldTrialLongestWordHit() {
        BizIndicatorSynonym first = group(1L, 11L, "IMPL-A04", "项目总投资");
        BizIndicatorSynonym second = group(2L, 12L, "FIN-B10", "本息覆盖倍数");
        when(synonymMapper.selectList(any())).thenReturn(List.of(first, second));
        when(wordMapper.selectList(any())).thenReturn(List.of(
                word(1L, "项目总投资"), word(1L, "总投资"), word(1L, "概算总投资"),
                word(2L, "本息覆盖倍数"), word(2L, "覆盖倍数")
        ));

        SynonymTrialVO result = service.trial("本项目概算总投资 401,328.44 万元，本息覆盖倍数 1.61。");

        assertThat(result.isMatched()).isTrue();
        assertThat(result.getHits()).hasSize(2);
        assertThat(result.getHits().get(0).getWord()).isEqualTo("概算总投资");
        assertThat(result.getHits().get(0).getIndicatorCode()).isEqualTo("IMPL-A04");
        assertThat(result.getHits().get(1).getWord()).isEqualTo("本息覆盖倍数");
        assertThat(result.getMessage()).contains("已归一 2 个指标");
    }

    @Test
    @DisplayName("试算未命中时提示未取到")
    void shouldTrialWithoutHit() {
        when(synonymMapper.selectList(any())).thenReturn(List.of(group(1L, 11L, "IMPL-A04", "项目总投资")));
        when(wordMapper.selectList(any())).thenReturn(List.of(word(1L, "项目总投资")));

        SynonymTrialVO result = service.trial("材料中没有任何相关表述。");

        assertThat(result.isMatched()).isFalse();
        assertThat(result.getHits()).isEmpty();
        assertThat(result.getMessage()).contains("未取到");
    }

    private BizIndicator indicator() {
        BizIndicator indicator = new BizIndicator();
        indicator.setId(11L);
        indicator.setParentId(1L);
        indicator.setLevel(2);
        indicator.setCode("IMPL-A04");
        indicator.setName("项目总投资");
        return indicator;
    }

    private BizIndicator category() {
        BizIndicator category = new BizIndicator();
        category.setId(1L);
        category.setLevel(1);
        category.setName("实施方案指标");
        return category;
    }

    private BizIndicatorSynonym group(Long id, Long indicatorId, String code, String name) {
        BizIndicatorSynonym group = new BizIndicatorSynonym();
        group.setId(id);
        group.setIndicatorId(indicatorId);
        group.setIndicatorCode(code);
        group.setIndicatorName(name);
        group.setStatus(BizIndicatorSynonym.STATUS_ENABLED);
        return group;
    }

    private BizIndicatorSynonymWord word(Long groupId, String word) {
        BizIndicatorSynonymWord item = new BizIndicatorSynonymWord();
        item.setGroupId(groupId);
        item.setWord(word);
        return item;
    }
}
