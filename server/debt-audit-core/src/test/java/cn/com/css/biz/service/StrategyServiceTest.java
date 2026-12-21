package cn.com.css.biz.service;

import cn.com.css.biz.dto.StrategyResolveVO;
import cn.com.css.biz.dto.StrategySaveRequest;
import cn.com.css.biz.entity.BizProjectRuleExclude;
import cn.com.css.biz.entity.BizRule;
import cn.com.css.biz.entity.BizRuleStrategy;
import cn.com.css.biz.entity.BizRuleStrategyRel;
import cn.com.css.biz.mapper.BizProjectRuleExcludeMapper;
import cn.com.css.biz.mapper.BizRuleMapper;
import cn.com.css.biz.mapper.BizRuleStrategyMapper;
import cn.com.css.biz.mapper.BizRuleStrategyRelMapper;
import cn.com.css.biz.service.impl.StrategyServiceImpl;
import cn.com.css.common.exception.BizException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.List;

@ExtendWith(MockitoExtension.class)
class StrategyServiceTest {

    @Mock
    private BizRuleStrategyMapper strategyMapper;
    @Mock
    private BizRuleStrategyRelMapper relMapper;
    @Mock
    private BizRuleMapper ruleMapper;
    @Mock
    private BizProjectRuleExcludeMapper excludeMapper;

    private StrategyService service;

    @BeforeEach
    void setUp() {
        service = new StrategyServiceImpl(strategyMapper, relMapper, ruleMapper, excludeMapper);
    }

    @Test
    @DisplayName("策略解析：按资金投向领域命中策略并剔除项目临时取消的规则")
    void shouldResolveRulesAndApplyExclusion() {
        when(strategyMapper.selectList(any())).thenReturn(List.of(strategy(1L, "MUNICIPAL", null)));
        when(relMapper.selectList(any())).thenReturn(List.of(rel(1L, 6L, "R-2026-012"), rel(1L, 8L, "R-2026-018")));
        when(ruleMapper.selectById(6L)).thenReturn(rule(6L, "R-2026-012", BizRule.STATUS_EFFECTIVE));
        when(ruleMapper.selectById(8L)).thenReturn(rule(8L, "R-2026-018", BizRule.STATUS_EFFECTIVE));
        when(excludeMapper.selectList(any())).thenReturn(List.of(exclusion(8L, "R-2026-018")));

        StrategyResolveVO vo = service.resolve("NEW", "MUNICIPAL", 100L);

        assertThat(vo.getStrategyNames()).containsExactly("跨文档关键数值一致性");
        assertThat(vo.getRules()).extracting("code").containsExactly("R-2026-012");
        assertThat(vo.getExcluded()).extracting("ruleCode").containsExactly("R-2026-018");
    }

    @Test
    @DisplayName("策略解析：资金投向领域不匹配时不返回规则")
    void shouldSkipUnmatchedField() {
        when(strategyMapper.selectList(any())).thenReturn(List.of(strategy(1L, "TRAFFIC", null)));

        StrategyResolveVO vo = service.resolve("NEW", "MUNICIPAL", null);

        assertThat(vo.getRules()).isEmpty();
        assertThat(vo.getStrategyNames()).isEmpty();
    }

    @Test
    @DisplayName("策略解析：项目类型不匹配时不返回规则")
    void shouldSkipUnmatchedProjectType() {
        when(strategyMapper.selectList(any())).thenReturn(List.of(strategy(1L, "MUNICIPAL", "NEW")));

        StrategyResolveVO vo = service.resolve("RENEW", "MUNICIPAL", null);

        assertThat(vo.getRules()).isEmpty();
    }

    @Test
    @DisplayName("策略解析：仅生效规则进入适用清单")
    void shouldExcludeDisabledRule() {
        when(strategyMapper.selectList(any())).thenReturn(List.of(strategy(1L, "MUNICIPAL", null)));
        when(relMapper.selectList(any())).thenReturn(List.of(rel(1L, 6L, "R-2026-012")));
        when(ruleMapper.selectById(6L)).thenReturn(rule(6L, "R-2026-012", BizRule.STATUS_DISABLED));

        StrategyResolveVO vo = service.resolve("NEW", "MUNICIPAL", null);

        assertThat(vo.getRules()).isEmpty();
    }

    @Test
    @DisplayName("新增策略必须关联至少一条规则")
    void shouldRejectStrategyWithoutRule() {
        StrategySaveRequest request = new StrategySaveRequest();
        request.setName("跨文档关键数值一致性");
        request.setAnalysisTypes(List.of("CONSISTENCY"));

        assertThatThrownBy(() -> service.create(request, "李晨霞"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("关联一条规则");
    }

    private BizRuleStrategy strategy(Long id, String fundField, String projectTypes) {
        BizRuleStrategy strategy = new BizRuleStrategy();
        strategy.setId(id);
        strategy.setName("跨文档关键数值一致性");
        strategy.setAnalysisTypes("CONSISTENCY");
        strategy.setFundField(fundField);
        strategy.setProjectTypes(projectTypes);
        strategy.setStatus(BizRuleStrategy.STATUS_EFFECTIVE);
        return strategy;
    }

    private BizRuleStrategyRel rel(Long strategyId, Long ruleId, String code) {
        BizRuleStrategyRel rel = new BizRuleStrategyRel();
        rel.setStrategyId(strategyId);
        rel.setRuleId(ruleId);
        rel.setRuleCode(code);
        return rel;
    }

    private BizRule rule(Long id, String code, String status) {
        BizRule rule = new BizRule();
        rule.setId(id);
        rule.setCode(code);
        rule.setName("规则" + code);
        rule.setRuleType(BizRule.TYPE_CODE);
        rule.setStatus(status);
        return rule;
    }

    private BizProjectRuleExclude exclusion(Long ruleId, String code) {
        BizProjectRuleExclude exclusion = new BizProjectRuleExclude();
        exclusion.setId(1L);
        exclusion.setProjectId(100L);
        exclusion.setRuleId(ruleId);
        exclusion.setRuleCode(code);
        exclusion.setReason("项目材料已线下确认");
        return exclusion;
    }
}
