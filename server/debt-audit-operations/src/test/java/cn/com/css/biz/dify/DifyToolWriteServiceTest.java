package cn.com.css.biz.dify;

import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.entity.BizIndicatorValue;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.entity.BizTaskRunProjectItem;
import cn.com.css.biz.mapper.BizIndicatorMapper;
import cn.com.css.biz.mapper.BizIndicatorValueMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectItemMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectMapper;
import cn.com.css.common.exception.BizException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Dify 写回服务单测：指标值幂等与人工修正优先、审核结论只写 AI 字段与复核完成拒绝。
 */
@ExtendWith(MockitoExtension.class)
class DifyToolWriteServiceTest {

    @Mock
    private BizProjectMapper projectMapper;

    @Mock
    private BizIndicatorMapper indicatorMapper;

    @Mock
    private BizIndicatorValueMapper valueMapper;

    @Mock
    private BizTaskRunProjectMapper runProjectMapper;

    @Mock
    private BizTaskRunProjectItemMapper itemMapper;

    @InjectMocks
    private DifyToolWriteService service;

    @Test
    @DisplayName("指标值写回：无既有值时新增一行并回填指标名称")
    void shouldInsertNewIndicatorValue() {
        when(projectMapper.selectById(20L)).thenReturn(project(20L));
        when(valueMapper.selectOne(any())).thenReturn(null);
        BizIndicator indicator = new BizIndicator();
        indicator.setId(7L);
        indicator.setCode("IMPL-A04");
        indicator.setName("项目总投资");
        when(indicatorMapper.selectOne(any())).thenReturn(indicator);

        Map<String, Object> body = service.writeIndicatorValues(20L,
                new DifyToolWriteService.IndicatorValuesRequest(89L, 2, List.of(
                        new DifyToolWriteService.IndicatorValueItem("IMPL-A04", "12000", "万元",
                                "可研批复.pdf", 3, "总投资 12000 万元", new BigDecimal("0.92"), null))),
                "Dify 工作流");

        assertThat(body).containsEntry("written", 1).containsEntry("skipped", 0);
        ArgumentCaptor<BizIndicatorValue> captor = ArgumentCaptor.forClass(BizIndicatorValue.class);
        verify(valueMapper).insert(captor.capture());
        BizIndicatorValue saved = captor.getValue();
        assertThat(saved.getProjectId()).isEqualTo(20L);
        assertThat(saved.getIndicatorCode()).isEqualTo("IMPL-A04");
        assertThat(saved.getIndicatorId()).isEqualTo(7L);
        assertThat(saved.getIndicatorName()).isEqualTo("项目总投资");
        assertThat(saved.getRunId()).isEqualTo(89L);
        assertThat(saved.getRoundNo()).isEqualTo(2);
        assertThat(saved.getCorrected()).isZero();
    }

    @Test
    @DisplayName("指标值写回：已有 AI 值按同一行覆盖，不新增重复记录")
    void shouldUpdateExistingValue() {
        when(projectMapper.selectById(20L)).thenReturn(project(20L));
        BizIndicatorValue existing = new BizIndicatorValue();
        existing.setId(55L);
        existing.setCorrected(0);
        existing.setValueText("10000");
        when(valueMapper.selectOne(any())).thenReturn(existing);

        Map<String, Object> body = service.writeIndicatorValues(20L,
                new DifyToolWriteService.IndicatorValuesRequest(null, null, List.of(
                        new DifyToolWriteService.IndicatorValueItem("IMPL-A04", "12000", "万元",
                                null, null, null, null, null))),
                "Dify 工作流");

        assertThat(body).containsEntry("written", 1);
        verify(valueMapper).updateById(any(BizIndicatorValue.class));
        verify(valueMapper, never()).insert(any(BizIndicatorValue.class));
    }

    @Test
    @DisplayName("指标值写回：人工修正值优先，不被工作流覆盖")
    void shouldSkipManuallyCorrectedValue() {
        when(projectMapper.selectById(20L)).thenReturn(project(20L));
        BizIndicatorValue corrected = new BizIndicatorValue();
        corrected.setId(56L);
        corrected.setCorrected(1);
        corrected.setValueText("9800");
        when(valueMapper.selectOne(any())).thenReturn(corrected);

        Map<String, Object> body = service.writeIndicatorValues(20L,
                new DifyToolWriteService.IndicatorValuesRequest(null, null, List.of(
                        new DifyToolWriteService.IndicatorValueItem("IMPL-A04", "12000", "万元",
                                null, null, null, null, null))),
                "Dify 工作流");

        assertThat(body).containsEntry("written", 0).containsEntry("skipped", 1);
        assertThat(((Map<?, ?>) ((List<?>) body.get("items")).get(0)).get("status"))
                .isEqualTo("SKIPPED_MANUAL");
        verify(valueMapper, never()).updateById(any(BizIndicatorValue.class));
        verify(valueMapper, never()).insert(any(BizIndicatorValue.class));
    }

    @Test
    @DisplayName("指标值写回：项目不存在时抛出业务异常")
    void shouldRejectMissingProject() {
        when(projectMapper.selectById(99L)).thenReturn(null);

        assertThatThrownBy(() -> service.writeIndicatorValues(99L,
                new DifyToolWriteService.IndicatorValuesRequest(null, null, List.of()), "Dify 工作流"))
                .isInstanceOf(BizException.class)
                .hasMessage("项目不存在或已删除");
    }

    @Test
    @DisplayName("审核结论写回：只写提交的 AI 字段，不出现人工确认字段")
    void shouldWriteAiConclusionOnly() {
        when(runProjectMapper.selectById(101L)).thenReturn(runProject(101L, BizTaskRunProject.REVIEW_DOING));
        BizTaskRunProjectItem item = new BizTaskRunProjectItem();
        item.setId(5L);
        item.setRunProjectId(101L);
        when(itemMapper.selectById(5L)).thenReturn(item);

        Map<String, Object> body = service.writeConclusions(101L, List.of(
                new DifyToolWriteService.ConclusionItem(5L, "FAIL", "资本金比例 18% 低于 20%",
                        "核对资本金来源", "结论为不通过", "可研批复.pdf", "资本金比例", "HIGH")),
                "Dify 工作流");

        assertThat(body).containsEntry("written", 1).containsEntry("skipped", 0);
        ArgumentCaptor<BizTaskRunProjectItem> captor = ArgumentCaptor.forClass(BizTaskRunProjectItem.class);
        verify(itemMapper).updateById(captor.capture());
        BizTaskRunProjectItem saved = captor.getValue();
        assertThat(saved.getId()).isEqualTo(5L);
        assertThat(saved.getConclusion()).isEqualTo("FAIL");
        assertThat(saved.getRiskLevel()).isEqualTo("HIGH");
        assertThat(saved.getConfirmResult()).isNull();
        assertThat(saved.getConfirmed()).isNull();
        assertThat(saved.getConfirmBy()).isNull();
    }

    @Test
    @DisplayName("审核结论写回：项目已完成复核时拒绝写入")
    void shouldRejectFinishedReview() {
        when(runProjectMapper.selectById(101L)).thenReturn(runProject(101L, BizTaskRunProject.REVIEW_DONE));

        assertThatThrownBy(() -> service.writeConclusions(101L, List.of(
                new DifyToolWriteService.ConclusionItem(5L, "FAIL", null, null, null, null, null, null)),
                "Dify 工作流"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已完成复核");
        verify(itemMapper, never()).updateById(any(BizTaskRunProjectItem.class));
    }

    @Test
    @DisplayName("审核结论写回：审核项不属于该项目时跳过")
    void shouldSkipForeignItem() {
        when(runProjectMapper.selectById(101L)).thenReturn(runProject(101L, BizTaskRunProject.REVIEW_PENDING));
        BizTaskRunProjectItem foreign = new BizTaskRunProjectItem();
        foreign.setId(9L);
        foreign.setRunProjectId(202L);
        when(itemMapper.selectById(9L)).thenReturn(foreign);

        Map<String, Object> body = service.writeConclusions(101L, List.of(
                new DifyToolWriteService.ConclusionItem(9L, "PASS", null, null, null, null, null, null)),
                "Dify 工作流");

        assertThat(body).containsEntry("written", 0).containsEntry("skipped", 1);
        assertThat(((Map<?, ?>) ((List<?>) body.get("items")).get(0)).get("status"))
                .isEqualTo("SKIPPED_NOT_FOUND");
        verify(itemMapper, never()).updateById(any(BizTaskRunProjectItem.class));
    }

    private static BizProject project(Long id) {
        BizProject project = new BizProject();
        project.setId(id);
        project.setProjectCode("P-2026-020");
        project.setProjectName("示例项目");
        project.setStatus(1);
        return project;
    }

    private static BizTaskRunProject runProject(Long id, String reviewStatus) {
        BizTaskRunProject row = new BizTaskRunProject();
        row.setId(id);
        row.setReviewStatus(reviewStatus);
        return row;
    }
}
