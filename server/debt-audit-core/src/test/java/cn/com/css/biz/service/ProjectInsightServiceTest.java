package cn.com.css.biz.service;

import cn.com.css.biz.dto.KbSearchResultVO;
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
import cn.com.css.biz.service.impl.ProjectInsightServiceImpl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class ProjectInsightServiceTest {

    @Mock
    private BizTaskRunProjectItemMapper runItemMapper;
    @Mock
    private BizIndicatorValueMapper indicatorValueMapper;
    @Mock
    private BizProjectMapper projectMapper;
    @Mock
    private KbService kbService;

    private ProjectInsightService service;

    @BeforeEach
    void setUp() {
        service = new ProjectInsightServiceImpl(runItemMapper, indicatorValueMapper, projectMapper, kbService);
    }

    @Test
    @DisplayName("规则命中只取最近一轮执行结果")
    void shouldReturnLatestRunRuleHits() {
        when(runItemMapper.selectList(any())).thenReturn(List.of(
                item(1L, 11L, "资金投向", "PASS"),
                item(2L, 12L, "资金投向", "FAIL")));

        List<ProjectRuleHitVO> hits = service.ruleHits(5L, 9L);

        assertThat(hits).hasSize(1);
        assertThat(hits.get(0).getRunId()).isEqualTo(12L);
        assertThat(hits.get(0).getConclusion()).isEqualTo("FAIL");
    }

    @Test
    @DisplayName("指标值按指标编码取最新轮次")
    void shouldKeepLatestIndicatorValuePerCode() {
        when(indicatorValueMapper.selectList(any())).thenReturn(List.of(
                value("IND_01", 2, "1200", "万元"),
                value("IND_01", 1, "1000", "万元"),
                value("IND_02", 1, "80", "%")));

        List<ProjectIndicatorVO> indicators = service.indicators(9L);

        assertThat(indicators).hasSize(2);
        assertThat(indicators.get(0).getIndicatorCode()).isEqualTo("IND_01");
        assertThat(indicators.get(0).getValueText()).isEqualTo("1200");
        assertThat(indicators.get(0).getRoundNo()).isEqualTo(2);
    }

    @Test
    @DisplayName("指标值存在人工修正时优先展示修正值，即使最新轮次为模型提取值")
    void shouldPreferCorrectedIndicatorValue() {
        BizIndicatorValue latest = value("IND_01", 3, "模型本次提取的错误项目名", "");
        BizIndicatorValue corrected = value("IND_01", 1, "人工确认的正确项目名", "");
        corrected.setCorrected(1);
        when(indicatorValueMapper.selectList(any())).thenReturn(List.of(latest, corrected));

        List<ProjectIndicatorVO> indicators = service.indicators(9L);

        assertThat(indicators).hasSize(1);
        assertThat(indicators.get(0).getValueText()).isEqualTo("人工确认的正确项目名");
        assertThat(indicators.get(0).getCorrected()).isEqualTo(1);
    }

    @Test
    @DisplayName("存在项目级知识库时只在项目库内按项目名称检索并标注口径")
    void shouldSearchInProjectLib() {
        BizProject project = new BizProject();
        project.setProjectName("城区产业园区基础设施建设项目");
        when(projectMapper.selectById(9L)).thenReturn(project);
        BizKbLib projectLib = new BizKbLib();
        projectLib.setId(12L);
        projectLib.setName("项目1");
        when(kbService.visibleProjectLib(9L)).thenReturn(projectLib);
        KbSearchResultVO hit = new KbSearchResultVO();
        hit.setDocName("实施方案.pdf");
        hit.setContent("产业园区基础设施应符合投向领域要求");
        when(kbService.search("城区产业园区基础设施建设项目", 12L, 6)).thenReturn(List.of(hit));

        ProjectKnowledgeVO result = service.knowledge(9L, null);

        assertThat(result.getScope()).isEqualTo(KbVisibilityService.SCOPE_PROJECT);
        assertThat(result.getLibId()).isEqualTo(12L);
        assertThat(result.getLibName()).isEqualTo("项目1");
        assertThat(result.getResults()).hasSize(1);
        assertThat(result.getResults().get(0).getDocName()).isEqualTo("实施方案.pdf");
    }

    @Test
    @DisplayName("无项目级知识库时回落为项目名称全库检索并标注口径")
    void shouldFallbackToGlobalSearchWithoutProjectLib() {
        BizProject project = new BizProject();
        project.setProjectName("城区产业园区基础设施建设项目");
        when(projectMapper.selectById(9L)).thenReturn(project);
        when(kbService.visibleProjectLib(9L)).thenReturn(null);
        KbSearchResultVO hit = new KbSearchResultVO();
        hit.setDocName("专项债券管理办法.pdf");
        when(kbService.search(eq("城区产业园区基础设施建设项目"), isNull(), eq(6))).thenReturn(List.of(hit));

        ProjectKnowledgeVO result = service.knowledge(9L, null);

        assertThat(result.getScope()).isEqualTo(KbVisibilityService.SCOPE_GLOBAL);
        assertThat(result.getLibId()).isNull();
        assertThat(result.getResults()).hasSize(1);
    }

    private BizTaskRunProjectItem item(Long id, Long runId, String dim, String conclusion) {
        BizTaskRunProjectItem item = new BizTaskRunProjectItem();
        item.setId(id);
        item.setRunId(runId);
        item.setTaskId(5L);
        item.setProjectId(9L);
        item.setDim(dim);
        item.setRuleCode("R-" + id);
        item.setConclusion(conclusion);
        return item;
    }

    private BizIndicatorValue value(String code, int round, String text, String unit) {
        BizIndicatorValue value = new BizIndicatorValue();
        value.setProjectId(9L);
        value.setIndicatorCode(code);
        value.setIndicatorName("指标" + code);
        value.setRoundNo(round);
        value.setValueText(text);
        value.setUnit(unit);
        value.setConfidence(new BigDecimal("0.9200"));
        return value;
    }
}
