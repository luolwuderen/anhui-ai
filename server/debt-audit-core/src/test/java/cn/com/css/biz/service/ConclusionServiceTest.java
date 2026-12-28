package cn.com.css.biz.service;

import cn.com.css.biz.dto.ConclusionConfigVO;
import cn.com.css.biz.dto.ConclusionElemVO;
import cn.com.css.biz.dto.ConclusionPreviewRequest;
import cn.com.css.biz.dto.ConclusionPreviewVO;
import cn.com.css.biz.entity.BizRuleConclusionElem;
import cn.com.css.biz.entity.BizRuleConclusionItem;
import cn.com.css.biz.entity.BizRuleProjectRule;
import cn.com.css.biz.entity.BizRuleRiskRule;
import cn.com.css.biz.mapper.BizRuleConclusionElemMapper;
import cn.com.css.biz.mapper.BizRuleConclusionItemMapper;
import cn.com.css.biz.mapper.BizRuleMapper;
import cn.com.css.biz.mapper.BizRuleProjectRuleMapper;
import cn.com.css.biz.mapper.BizRuleRiskRuleMapper;
import cn.com.css.biz.service.impl.ConclusionServiceImpl;
import cn.com.css.common.exception.BizException;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

@ExtendWith(MockitoExtension.class)
class ConclusionServiceTest {

    @Mock
    private BizRuleConclusionElemMapper elemMapper;
    @Mock
    private BizRuleConclusionItemMapper itemMapper;
    @Mock
    private BizRuleProjectRuleMapper projectRuleMapper;
    @Mock
    private BizRuleRiskRuleMapper riskRuleMapper;
    @Mock
    private BizRuleMapper ruleMapper;

    private ConclusionService service;

    @BeforeEach
    void setUp() {
        service = new ConclusionServiceImpl(elemMapper, itemMapper, projectRuleMapper,
                riskRuleMapper, ruleMapper, new ObjectMapper());
    }

    @Test
    @DisplayName("结论汇总：存在不通过时映射建议不通过并按关键规则数判定高风险")
    void shouldMapFailConclusionAndHighRisk() {
        stubConfig();
        ConclusionPreviewRequest request = new ConclusionPreviewRequest();
        request.setPassCnt(10);
        request.setFailCnt(2);
        request.setNaCnt(1);
        request.setKeyFailCnt(3);

        ConclusionPreviewVO vo = service.preview(request);

        assertThat(vo.getProjectConclusion()).isEqualTo("PC-02");
        assertThat(vo.getConclusionName()).isEqualTo("建议不通过");
        assertThat(vo.getRiskLevel()).isEqualTo("HIGH");
        assertThat(vo.getRiskLevelName()).isEqualTo("高风险");
    }

    @Test
    @DisplayName("结论汇总：无异常时走兜底结论与低风险")
    void shouldUseBackupConclusion() {
        stubConfig();
        ConclusionPreviewRequest request = new ConclusionPreviewRequest();
        request.setPassCnt(12);
        request.setKeyFailCnt(0);

        ConclusionPreviewVO vo = service.preview(request);

        assertThat(vo.getProjectConclusion()).isEqualTo("PC-01");
        assertThat(vo.getConclusionName()).isEqualTo("建议通过");
        assertThat(vo.getRiskLevel()).isEqualTo("LOW");
    }

    @Test
    @DisplayName("结论汇总：仅有依据不足时映射依据不足结论")
    void shouldMapInsufficientConclusion() {
        stubConfig();
        ConclusionPreviewRequest request = new ConclusionPreviewRequest();
        request.setPassCnt(8);
        request.setNaCnt(2);

        ConclusionPreviewVO vo = service.preview(request);

        assertThat(vo.getProjectConclusion()).isEqualTo("PC-03");
        assertThat(vo.getConclusionName()).isEqualTo("依据不足");
    }

    @Test
    @DisplayName("保存校验：缺少兜底规则时拒绝保存")
    void shouldRejectSaveWithoutBackup() {
        ConclusionConfigVO config = new ConclusionConfigVO();
        BizRuleProjectRule rule = new BizRuleProjectRule();
        rule.setConclusion("PC-02");
        rule.setIsBackup(0);
        rule.setEnabled(1);
        rule.setCondsJson("[]");
        config.setProjectRules(List.of(rule));

        assertThatThrownBy(() -> service.save(config, "李晨霞"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("兜底规则");
    }

    @Test
    @DisplayName("保存校验：未启用风险等级规则时拒绝保存")
    void shouldRejectSaveWithoutRiskRule() {
        ConclusionConfigVO config = new ConclusionConfigVO();
        BizRuleProjectRule backup = new BizRuleProjectRule();
        backup.setConclusion("PC-01");
        backup.setIsBackup(1);
        backup.setEnabled(1);
        BizRuleProjectRule fail = new BizRuleProjectRule();
        fail.setConclusion("PC-02");
        fail.setIsBackup(0);
        fail.setEnabled(1);
        fail.setCondsJson("[]");
        config.setProjectRules(List.of(fail, backup));
        config.setRiskRules(List.of());

        assertThatThrownBy(() -> service.save(config, "李晨霞"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("风险等级");
    }

    @Test
    @DisplayName("保存要素集合时删除本次缺失的审核项要素及其取值")
    void shouldDeleteMissingItemsWhenSaveElems() {
        BizRuleConclusionElem storedResult = elem(1L, "ITEM", "RESULT");
        BizRuleConclusionElem storedHint = elem(4L, "ITEM", "HINT");
        when(elemMapper.selectList(any())).thenReturn(List.of(storedResult, storedHint));
        when(elemMapper.selectById(1L)).thenReturn(storedResult);

        ConclusionElemVO result = new ConclusionElemVO();
        result.setId(1L);
        result.setScope("ITEM");
        result.setCode("RESULT");
        result.setName("结论状态");
        result.setElemType("ENUM");
        result.setStatus("EFFECTIVE");
        result.setShowFlag(1);
        ConclusionElemVO project = new ConclusionElemVO();
        project.setId(7L);
        project.setScope("PROJECT");
        project.setCode("PRES");
        project.setName("项目结论取值");
        project.setElemType("ENUM");
        project.setStatus("EFFECTIVE");
        project.setShowFlag(1);

        ConclusionConfigVO config = new ConclusionConfigVO();
        config.setElems(List.of(result, project));
        config.setProjectRules(List.of(
                projectRule("PC-02", 0, "[]", 1),
                projectRule("PC-01", 1, "[]", 99)));
        config.setRiskRules(List.of(riskRule("HIGH", 1)));

        service.save(config, "测试");

        verify(itemMapper, atLeastOnce()).delete(any());
        verify(elemMapper).deleteBatchIds(List.of(4L));
    }

    private BizRuleConclusionElem elem(Long id, String scope, String code) {
        BizRuleConclusionElem elem = new BizRuleConclusionElem();
        elem.setId(id);
        elem.setScope(scope);
        elem.setCode(code);
        elem.setName(code);
        elem.setElemType("TEXT");
        elem.setStatus("EFFECTIVE");
        elem.setShowFlag(1);
        return elem;
    }

    private void stubConfig() {
        when(projectRuleMapper.selectList(any())).thenReturn(List.of(
                projectRule("PC-02", 0, "[{\"field\":\"fail_cnt\",\"op\":\"GE\",\"value\":1}]", 1),
                projectRule("PC-03", 0, "[{\"field\":\"na_cnt\",\"op\":\"GE\",\"value\":1}]", 2),
                projectRule("PC-01", 1, "[]", 99)));
        when(riskRuleMapper.selectList(any())).thenReturn(List.of(
                riskRule("HIGH", 3), riskRule("MID", 1)));
        when(itemMapper.selectList(any())).thenReturn(List.of(
                item("PC-01", "建议通过"), item("PC-02", "建议不通过"), item("PC-03", "依据不足")));
    }

    private BizRuleProjectRule projectRule(String conclusion, int backup, String conds, int sort) {
        BizRuleProjectRule rule = new BizRuleProjectRule();
        rule.setConclusion(conclusion);
        rule.setIsBackup(backup);
        rule.setEnabled(1);
        rule.setJoinType("AND");
        rule.setCondsJson(conds);
        rule.setSortNo(sort);
        return rule;
    }

    private BizRuleRiskRule riskRule(String level, int threshold) {
        BizRuleRiskRule rule = new BizRuleRiskRule();
        rule.setRiskLevel(level);
        rule.setThreshold(threshold);
        rule.setOp("GE");
        rule.setEnabled(1);
        return rule;
    }

    private BizRuleConclusionItem item(String code, String name) {
        BizRuleConclusionItem item = new BizRuleConclusionItem();
        item.setElemCode("PRES");
        item.setCode(code);
        item.setName(name);
        return item;
    }
}
