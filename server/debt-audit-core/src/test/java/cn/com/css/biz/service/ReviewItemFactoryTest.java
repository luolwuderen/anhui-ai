package cn.com.css.biz.service;

import cn.com.css.biz.dto.ExecutedRuleResult;
import cn.com.css.biz.entity.BizRule;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.entity.BizTaskRunProjectItem;
import cn.com.css.biz.mapper.BizRuleMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectItemMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReviewItemFactoryTest {

    @Mock
    private BizTaskRunProjectItemMapper itemMapper;
    @Mock
    private BizRuleMapper ruleMapper;

    private ReviewItemFactory factory;

    @BeforeEach
    void setUp() {
        factory = new ReviewItemFactory(itemMapper, ruleMapper);
    }

    @Test
    @DisplayName("建议通过的项目生成 4 个全部通过的审核项")
    void shouldCreateAllPassItems() {
        BizTaskRunProject row = rowOf(BizTaskRunProject.STATUS_PASS);

        factory.createFor(row);

        List<BizTaskRunProjectItem> items = capturedItems(4);
        assertThat(items).extracting(BizTaskRunProjectItem::getSort).containsExactly(1, 2, 3, 4);
        assertThat(items).allSatisfy(item -> {
            assertThat(item.getConclusion()).isEqualTo(BizTaskRunProject.STATUS_PASS);
            assertThat(item.getRunProjectId()).isEqualTo(31L);
            assertThat(item.getRunId()).isEqualTo(7L);
            assertThat(item.getProjectId()).isEqualTo(4L);
            assertThat(item.getDim()).isNotBlank();
            assertThat(item.getRuleCode()).startsWith("R-2026-");
            assertThat(item.getBasis()).isNotBlank();
            assertThat(item.getLocationFile()).isEqualTo("项目实施方案.pdf");
            assertThat(item.getConfirmed()).isZero();
        });
        assertThat(row.getItemTotal()).isEqualTo(4);
        assertThat(row.getConfirmedCount()).isZero();
        assertThat(row.getRiskLevel()).isEqualTo(BizTaskRunProject.RISK_LOW);
    }

    @Test
    @DisplayName("建议不通过的项目命中盖章与财务规则并判为高风险")
    void shouldCreateFailItemsWithHighRisk() {
        BizTaskRunProject row = rowOf(BizTaskRunProject.STATUS_FAIL);

        factory.createFor(row);

        List<BizTaskRunProjectItem> items = capturedItems(4);
        assertThat(items).filteredOn(item -> BizTaskRunProject.STATUS_FAIL.equals(item.getConclusion()))
                .extracting(BizTaskRunProjectItem::getSort)
                .containsExactly(2, 4);
        assertThat(row.getRiskLevel()).isEqualTo(BizTaskRunProject.RISK_HIGH);
    }

    @Test
    @DisplayName("依据不足的项目命中同文一致性与财务规则并判为中风险")
    void shouldCreateInsufficientItemsWithMidRisk() {
        BizTaskRunProject row = rowOf(BizTaskRunProject.STATUS_INSUFFICIENT);

        factory.createFor(row);

        List<BizTaskRunProjectItem> items = capturedItems(4);
        assertThat(items).filteredOn(item -> BizTaskRunProject.STATUS_INSUFFICIENT.equals(item.getConclusion()))
                .extracting(BizTaskRunProjectItem::getSort)
                .containsExactly(1, 4);
        assertThat(row.getRiskLevel()).isEqualTo(BizTaskRunProject.RISK_MID);
    }

    @Test
    @DisplayName("按流程实际规则输出生成审核项，并用规则库元数据补全口径")
    void shouldCreateItemsFromExecutedRules() {
        BizTaskRunProject row = rowOf(BizTaskRunProject.STATUS_INSUFFICIENT);
        BizRule rule = new BizRule();
        rule.setId(8L);
        rule.setCode("R-2026-018");
        rule.setName("本息覆盖倍数合规校验");
        rule.setL1("项目收益平衡");
        rule.setDescription("本息覆盖倍数是否达到 1.2 参考线");
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule));

        ExecutedRuleResult first = new ExecutedRuleResult(
                4L, "R-2026-063", "项目名称一致性校验", "项目一致性",
                "项目名称需一致", "INSUFFICIENT", "MEDIUM",
                "缺少指标值 IMPL-A01@SFA", null, List.of("IMPL-A01@SFA"), null, null);
        ExecutedRuleResult second = new ExecutedRuleResult(
                8L, "R-2026-018", null, null, null, "INSUFFICIENT", null,
                "缺少指标值 FIN-B10@CPB", null, List.of("FIN-B10@CPB"), null, null);

        factory.createFor(row, List.of(first, second));

        List<BizTaskRunProjectItem> items = capturedItems(2);
        assertThat(items).extracting(BizTaskRunProjectItem::getSort).containsExactly(1, 2);
        assertThat(items).extracting(BizTaskRunProjectItem::getRuleCode)
                .containsExactly("R-2026-063", "R-2026-018");
        BizTaskRunProjectItem enriched = items.get(1);
        assertThat(enriched.getDim()).isEqualTo("项目收益平衡：本息覆盖倍数合规校验");
        assertThat(enriched.getRuleDesc()).isEqualTo("本息覆盖倍数是否达到 1.2 参考线");
        assertThat(enriched.getBasis()).contains("缺少指标值 FIN-B10@CPB");
        assertThat(enriched.getRiskLevel()).isEqualTo(BizTaskRunProject.RISK_MID);
        assertThat(row.getItemTotal()).isEqualTo(2);
        assertThat(row.getConfirmedCount()).isZero();
        assertThat(row.getRiskLevel()).isEqualTo(BizTaskRunProject.RISK_MID);
    }

    @Test
    @DisplayName("流程实际执行 0 条规则时不回退伪造固定审核项")
    void shouldKeepZeroItemsWhenWorkflowReturnedEmptyRules() {
        BizTaskRunProject row = rowOf(BizTaskRunProject.STATUS_INSUFFICIENT);

        factory.createFor(row, List.of());

        verify(itemMapper, never()).insert(any(BizTaskRunProjectItem.class));
        assertThat(row.getItemTotal()).isZero();
        assertThat(row.getRiskLevel()).isEqualTo(BizTaskRunProject.RISK_MID);
    }

    @Test
    @DisplayName("未产出结论的项目不生成审核项")
    void shouldSkipWhenStatusNotFinal() {
        BizTaskRunProject row = rowOf(BizTaskRunProject.STATUS_RUNNING);

        factory.createFor(row);

        verify(itemMapper, never()).insert(any(BizTaskRunProjectItem.class));
        assertThat(row.getItemTotal()).isNull();
        assertThat(row.getRiskLevel()).isNull();
    }

    private BizTaskRunProject rowOf(String status) {
        BizTaskRunProject row = new BizTaskRunProject();
        row.setId(31L);
        row.setRunId(7L);
        row.setTaskId(2L);
        row.setProjectId(4L);
        row.setStatus(status);
        return row;
    }

    private List<BizTaskRunProjectItem> capturedItems(int expected) {
        ArgumentCaptor<BizTaskRunProjectItem> captor = ArgumentCaptor.forClass(BizTaskRunProjectItem.class);
        verify(itemMapper, times(expected)).insert(captor.capture());
        return captor.getAllValues();
    }
}
