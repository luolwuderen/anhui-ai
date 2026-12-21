package cn.com.css.biz.rule;

import cn.com.css.biz.dto.RuleEvalResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RuleExpressionEngineTest {

    private final RuleExpressionEngine engine = new RuleExpressionEngine();

    @Test
    @DisplayName("正向用例：跨文档数值一致判定通过")
    void shouldPassWhenValuesEqual() {
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("IMPL-A04@SFA", "45300.00");
        vars.put("IMPL-A04@CPB", "45,300");
        vars.put("IMPL-A04@LGL", "45300.0");

        RuleEvalResult result = engine.evaluate(
                "SIMILAR(IMPL-A04@SFA, IMPL-A04@CPB, 0) AND SIMILAR(IMPL-A04@CPB, IMPL-A04@LGL, 0)", vars);

        assertThat(result.getConclusion()).isEqualTo(RuleEvalResult.PASS);
        assertThat(result.isPassed()).isTrue();
    }

    @Test
    @DisplayName("反向用例：数值差异超出容差判定不通过")
    void shouldFailWhenValuesDiffer() {
        Map<String, Object> vars = Map.of("IMPL-A04@SFA", "45300", "IMPL-A04@CPB", "45301");

        RuleEvalResult result = engine.evaluate("EQ(IMPL-A04@SFA, IMPL-A04@CPB)", vars);

        assertThat(result.getConclusion()).isEqualTo(RuleEvalResult.FAIL);
        assertThat(result.isPassed()).isFalse();
    }

    @Test
    @DisplayName("边界用例：等于阈值视为达标，容差内允许差异")
    void shouldHandleBoundary() {
        assertThat(engine.evaluate("FIN-B10@CPB >= 1.2",
                Map.of("FIN-B10@CPB", "1.2")).getConclusion()).isEqualTo(RuleEvalResult.PASS);
        assertThat(engine.evaluate("SIMILAR(IMPL-A04@SFA, IMPL-A04@CPB, 0.01)",
                Map.of("IMPL-A04@SFA", "45300.00", "IMPL-A04@CPB", "45300.005"))
                .getConclusion()).isEqualTo(RuleEvalResult.PASS);
    }

    @Test
    @DisplayName("依据不足：缺少指标变量时返回 INSUFFICIENT 并列出缺失变量")
    void shouldReturnInsufficientWhenVariableMissing() {
        RuleEvalResult result = engine.evaluate("IMPL-A04@SFA == IMPL-A04@CPB",
                Map.of("IMPL-A04@SFA", "45300"));

        assertThat(result.getConclusion()).isEqualTo(RuleEvalResult.INSUFFICIENT);
        assertThat(result.getMissingVariables()).containsExactly("IMPL-A04@CPB");
        assertThat(result.getMessage()).contains("依据不足");
    }

    @Test
    @DisplayName("白名单校验：非法函数与非法字符均被拒绝")
    void shouldRejectUnsafeExpression() {
        assertThatThrownBy(() -> engine.compile("SYSTEM(1)"))
                .isInstanceOf(ExpressionException.class)
                .hasMessageContaining("不在白名单内");
        assertThatThrownBy(() -> engine.compile("1 $ 2"))
                .isInstanceOf(ExpressionException.class)
                .hasMessageContaining("不在白名单内");
    }

    @Test
    @DisplayName("语法校验：缺少右括号时给出可读错误")
    void shouldRejectInvalidSyntax() {
        assertThatThrownBy(() -> engine.compile("(FIN-B10@CPB >= 1.2"))
                .isInstanceOf(ExpressionException.class)
                .hasMessageContaining("缺少右括号");
    }

    @Test
    @DisplayName("函数白名单：文本包含与日期比较可正常求值")
    void shouldSupportTextAndDateFunctions() {
        assertThat(engine.evaluate("CONTAINS(IMPL-A08@SFA, \"建设期\") AND DATE_BEFORE(IMPL-DATE@SFA, \"2026-01-01\")",
                Map.of("IMPL-A08@SFA", "项目建设期 36 个月", "IMPL-DATE@SFA", "2025 年 11 月 20 日"))
                .getConclusion()).isEqualTo(RuleEvalResult.PASS);
    }

    @Test
    @DisplayName("文本相似度：忽略空白、标点和全半角差异，按阈值判定")
    void shouldCompareTextSimilarity() {
        Map<String, Object> vars = Map.of(
                "A@SFA", "合肥新桥机场 S1 线工程（寿县建设段）",
                "B@UNIT", "合肥新桥机场S1线工程(寿县建设段)"
        );

        RuleEvalResult pass = engine.evaluate("TEXT_SIMILAR(A@SFA, B@UNIT, 0.95)", vars);
        assertThat(pass.getConclusion()).isEqualTo(RuleEvalResult.PASS);

        RuleEvalResult fail = engine.evaluate("TEXT_SIMILAR(A@SFA, \"完全不同的项目名称\", 0.90)", vars);
        assertThat(fail.getConclusion()).isEqualTo(RuleEvalResult.FAIL);
    }

    @Test
    @DisplayName("金额一致：兼容千分位、万元/亿元单位和取整差异")
    void shouldCompareAmountWithUnitAndRounding() {
        Map<String, Object> vars = Map.of(
                "A@SFA", "项目总投资 401,328.44 万元",
                "B@UNIT", "401328",
                "C@CPB", "40.132844 亿元"
        );

        assertThat(engine.evaluate("AMOUNT_EQ(A@SFA, B@UNIT)", vars).getConclusion())
                .isEqualTo(RuleEvalResult.PASS);
        assertThat(engine.evaluate("AMOUNT_EQ(A@SFA, C@CPB)", vars).getConclusion())
                .isEqualTo(RuleEvalResult.PASS);
        assertThat(engine.evaluate("AMOUNT_EQ(A@SFA, \"300000万元\")", vars).getConclusion())
                .isEqualTo(RuleEvalResult.FAIL);
    }

    @Test
    @DisplayName("表达式必须返回布尔结果")
    void shouldRejectNonBooleanResult() {
        assertThatThrownBy(() -> engine.evaluate("IMPL-A04@SFA + 1", Map.of("IMPL-A04@SFA", "1")))
                .isInstanceOf(ExpressionException.class)
                .hasMessageContaining("布尔");
    }
}
