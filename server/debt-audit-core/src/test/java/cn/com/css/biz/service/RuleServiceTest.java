package cn.com.css.biz.service;

import cn.com.css.biz.ai.AiChatResult;
import cn.com.css.biz.ai.exception.AiModelException;
import cn.com.css.biz.ai.AiModelGateway;
import cn.com.css.biz.dto.AiTestResultVO;
import cn.com.css.biz.dto.RuleCategorySaveRequest;
import cn.com.css.biz.dto.RuleEvalResult;
import cn.com.css.biz.dto.RuleSaveRequest;
import cn.com.css.biz.dto.RuleTestResultVO;
import cn.com.css.biz.entity.BizRule;
import cn.com.css.biz.entity.BizRuleCategory;
import cn.com.css.biz.entity.BizRuleVersion;
import cn.com.css.biz.mapper.BizAiPromptMapper;
import cn.com.css.biz.mapper.BizRuleCaseMapper;
import cn.com.css.biz.mapper.BizRuleCategoryMapper;
import cn.com.css.biz.mapper.BizRuleMapper;
import cn.com.css.biz.mapper.BizRuleOcrItemMapper;
import cn.com.css.biz.mapper.BizRuleSealItemMapper;
import cn.com.css.biz.mapper.BizRuleVersionMapper;
import cn.com.css.biz.rule.RuleExpressionEngine;
import cn.com.css.biz.service.impl.AiPromptServiceImpl;
import cn.com.css.biz.service.impl.RuleServiceImpl;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.mapper.SysDictItemMapper;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

@ExtendWith(MockitoExtension.class)
class RuleServiceTest {

    @Mock
    private BizRuleMapper ruleMapper;
    @Mock
    private BizRuleCategoryMapper categoryMapper;
    @Mock
    private BizRuleSealItemMapper sealItemMapper;
    @Mock
    private BizRuleOcrItemMapper ocrItemMapper;
    @Mock
    private BizRuleVersionMapper versionMapper;
    @Mock
    private BizRuleCaseMapper caseMapper;
    @Mock
    private AiModelGateway aiGateway;
    @Mock
    private BizAiPromptMapper promptMapper;
    @Mock
    private SysDictItemMapper dictItemMapper;

    private RuleService service;

    @BeforeEach
    void setUp() {
        service = new RuleServiceImpl(ruleMapper, categoryMapper, sealItemMapper, ocrItemMapper, versionMapper,
                caseMapper, new RuleExpressionEngine(), new ObjectMapper(), aiGateway,
                new AiPromptServiceImpl(promptMapper, dictItemMapper),
                new cn.com.css.biz.queue.impl.ResourceQueueServiceImpl(
                        org.mockito.Mockito.mock(cn.com.css.system.mapper.SysParamMapper.class)));
    }

    @Test
    @DisplayName("接入模型通道后 AI 规则试跑使用模型研判结果")
    void shouldUseModelForAiTest() {
        BizRule rule = aiRule();
        when(ruleMapper.selectById(7L)).thenReturn(rule);
        when(aiGateway.isConfigured()).thenReturn(true);
        when(aiGateway.chat(any(), any(), any(), anyBoolean())).thenReturn(new AiChatResult(
                "RULE", "Qwen3-235B-A22B",
                "```json\n{\"conclusion\":\"FAIL\",\"basis\":\"印章缺失\",\"confidence\":0.88}\n```",
                "", 120, 30, 0, 150, 0, 800));

        AiTestResultVO vo = service.aiTest(7L, "材料未加盖公章");

        assertThat(vo.getConclusion()).isEqualTo(RuleEvalResult.FAIL);
        assertThat(vo.getBasis()).isEqualTo("印章缺失");
        assertThat(vo.getConfidence()).isEqualByComparingTo("0.8800");
        assertThat(vo.getLocation()).contains("Qwen3-235B-A22B");
        assertThat(vo.getMessage()).contains("Qwen3-235B-A22B");
    }

    @Test
    @DisplayName("模型通道不可用时 AI 试跑按本地规则兜底并明确标注")
    void shouldFallbackToLocalWhenModelFails() {
        BizRule rule = aiRule();
        when(ruleMapper.selectById(7L)).thenReturn(rule);
        when(aiGateway.isConfigured()).thenReturn(true);
        when(aiGateway.chat(any(), any(), any(), anyBoolean()))
                .thenThrow(new AiModelException(AiModelException.RATE_LIMITED, "HTTP 429", true, 2));

        AiTestResultVO vo = service.aiTest(7L, "材料未加盖公章");

        assertThat(vo.getConclusion()).isEqualTo(RuleEvalResult.FAIL);
        assertThat(vo.getMessage()).contains("兜底").contains("429");
    }

    @Test
    @DisplayName("代码逻辑规则缺少样例数据时禁止保存")
    void shouldRejectSaveWithoutSampleTest() {
        when(ruleMapper.selectCount(any())).thenReturn(0L);
        RuleSaveRequest request = codeRule("EQ(IMPL-A01@SFA, UNIT-D01@UNIT)");

        assertThatThrownBy(() -> service.create(request, "李晨霞"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("样例数据");
    }

    @Test
    @DisplayName("代码逻辑规则样例测试通过后保存并写入初始版本")
    void shouldSaveAfterExpressionTestPassed() {
        when(ruleMapper.selectCount(any())).thenReturn(0L);
        RuleSaveRequest request = codeRule("EQ(IMPL-A01@SFA, UNIT-D01@UNIT)");
        request.setSampleData(Map.of("IMPL-A01@SFA", "城东产业园", "UNIT-D01@UNIT", "城东产业园"));

        BizRule saved = service.create(request, "李晨霞");

        assertThat(saved.getVersionNo()).isEqualTo("V1.0");
        assertThat(saved.getExprTested()).isEqualTo(1);
        assertThat(saved.getCreatedBy()).isEqualTo("李晨霞");
        verify(ruleMapper).insert(any(BizRule.class));
        ArgumentCaptor<BizRuleVersion> captor = ArgumentCaptor.forClass(BizRuleVersion.class);
        verify(versionMapper).insert(captor.capture());
        assertThat(captor.getValue().getChangeNote()).contains("新建规则");
    }

    @Test
    @DisplayName("表达式试算缺少指标值时禁止保存")
    void shouldRejectSaveWhenSampleInsufficient() {
        when(ruleMapper.selectCount(any())).thenReturn(0L);
        RuleSaveRequest request = codeRule("EQ(IMPL-A01@SFA, UNIT-D01@UNIT)");
        request.setSampleData(Map.of("IMPL-A01@SFA", "城东产业园"));

        assertThatThrownBy(() -> service.create(request, "李晨霞"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("依据不足");
    }

    @Test
    @DisplayName("表达式语法错误时返回可读的测试失败信息")
    void shouldRejectInvalidExpression() {
        RuleSaveRequest request = codeRule("IMPL-A01@SFA ==");
        request.setSampleData(Map.of("IMPL-A01@SFA", "城东产业园"));

        assertThatThrownBy(() -> service.test(request.getExpression(), request.getSampleData()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("表达式测试未通过");
    }

    @Test
    @DisplayName("未通过表达式测试的规则不能启用")
    void shouldRejectEnableUntestedRule() {
        BizRule rule = new BizRule();
        rule.setId(9L);
        rule.setCode("R-2026-099");
        rule.setRuleType(BizRule.TYPE_CODE);
        rule.setStatus(BizRule.STATUS_DRAFT);
        rule.setExprTested(0);
        when(ruleMapper.selectById(9L)).thenReturn(rule);

        assertThatThrownBy(() -> service.updateStatus(9L, BizRule.STATUS_EFFECTIVE, "李晨霞"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不能启用");
    }

    @Test
    @DisplayName("可新增一级规则分类并生成唯一编码")
    void shouldCreateRuleCategory() {
        when(categoryMapper.selectCount(any())).thenReturn(0L);
        RuleCategorySaveRequest request = new RuleCategorySaveRequest();
        request.setName("专项收入类");

        BizRuleCategory category = service.createCategory(request, "系统管理员");

        ArgumentCaptor<BizRuleCategory> captor = ArgumentCaptor.forClass(BizRuleCategory.class);
        verify(categoryMapper).insert(captor.capture());
        assertThat(captor.getValue().getParentId()).isZero();
        assertThat(captor.getValue().getCategoryName()).isEqualTo("专项收入类");
        assertThat(captor.getValue().getCategoryCode()).startsWith("CUSTOM_");
        assertThat(category).isNotNull();
    }

    @Test
    @DisplayName("分类下仍有规则时禁止删除")
    void shouldRejectDeleteCategoryWithRules() {
        BizRuleCategory category = new BizRuleCategory();
        category.setId(11L);
        category.setParentId(0L);
        when(categoryMapper.selectById(11L)).thenReturn(category);
        when(categoryMapper.selectCount(any())).thenReturn(0L);
        when(ruleMapper.selectCount(any())).thenReturn(3L);

        assertThatThrownBy(() -> service.deleteCategory(11L, "系统管理员"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("仍有规则");
    }

    @Test
    @DisplayName("表达式测试返回通过结论与耗时")
    void shouldReturnTestResult() {
        RuleTestResultVO result = service.test("EQ(IMPL-A01@SFA, UNIT-D01@UNIT)",
                Map.of("IMPL-A01@SFA", "城东产业园", "UNIT-D01@UNIT", "城东产业园"));

        assertThat(result.isPassed()).isTrue();
        assertThat(result.getConclusion()).isEqualTo("PASS");
        assertThat(result.isSyntaxOk()).isTrue();
    }

    private BizRule aiRule() {
        BizRule rule = new BizRule();
        rule.setId(7L);
        rule.setCode("SEAL-A01");
        rule.setName("申报材料印章齐全性");
        rule.setContent("申报材料应加盖申报单位公章，且印章清晰可辨");
        rule.setAnalysisType(BizRule.ANA_COMPLIANCE);
        rule.setRuleType(BizRule.TYPE_AI);
        rule.setStatus(BizRule.STATUS_EFFECTIVE);
        rule.setAiRetry(2);
        return rule;
    }

    private RuleSaveRequest codeRule(String expression) {
        RuleSaveRequest request = new RuleSaveRequest();
        request.setCode("R-2026-099");
        request.setName("项目名称一致性校验");
        request.setAnalysisType(BizRule.ANA_RATIONALITY);
        request.setRuleType(BizRule.TYPE_CODE);
        request.setL1("项目一致性");
        request.setL2("项目名称是否一致");
        request.setStatus(BizRule.STATUS_EFFECTIVE);
        request.setOwner("李晨霞");
        request.setExpression(expression);
        return request;
    }
}
