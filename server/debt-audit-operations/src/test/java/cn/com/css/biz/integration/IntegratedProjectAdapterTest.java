package cn.com.css.biz.integration;

import cn.com.css.biz.entity.BizProjectCandidate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class IntegratedProjectAdapterTest {

    private final IntegratedProjectAdapter adapter = new IntegratedProjectAdapter();

    @Test
    @DisplayName("驼峰字段完整映射为候选池实体并保留上游更新时间")
    void shouldMapCamelCaseProject() {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("projectCode", "P-2026-001");
        raw.put("projectName", "老城区排水管网改造");
        raw.put("region", "340100");
        raw.put("batch", "2026 年第三批次");
        raw.put("unit", "市城乡建设局");
        raw.put("projectType", "T01");
        raw.put("fundField", "F02");
        raw.put("applyAmount", 1200.5);
        raw.put("updatedAt", "2026-12-02 09:30:00");

        IntegratedProjectAdapter.CandidateMapping mapping = adapter.map(raw);

        assertThat(mapping.valid()).isTrue();
        BizProjectCandidate candidate = mapping.candidate();
        assertThat(candidate.getProjectCode()).isEqualTo("P-2026-001");
        assertThat(candidate.getProjectName()).isEqualTo("老城区排水管网改造");
        assertThat(candidate.getApplyAmount()).isEqualByComparingTo(new BigDecimal("1200.5"));
        assertThat(candidate.getSource()).isEqualTo(IntegratedProjectAdapter.SOURCE_DEBT);
        assertThat(candidate.getImported()).isZero();
        assertThat(mapping.updatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 2, 9, 30));
    }

    @Test
    @DisplayName("下划线字段与带千分位金额同样可解析")
    void shouldMapSnakeCaseAndAmountText() {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("project_code", "P-2");
        raw.put("project_name", "工业园区污水处理");
        raw.put("apply_amount", "3,200.00");
        raw.put("update_time", "2026-12-02T09:30:00.123+08:00");

        IntegratedProjectAdapter.CandidateMapping mapping = adapter.map(raw);

        assertThat(mapping.valid()).isTrue();
        assertThat(mapping.candidate().getApplyAmount()).isEqualByComparingTo(new BigDecimal("3200.00"));
        assertThat(mapping.updatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 2, 9, 30));
    }

    @Test
    @DisplayName("缺少项目编码或名称判为无效，不返回可写库的行")
    void shouldRejectMissingRequiredFields() {
        Map<String, Object> noCode = new LinkedHashMap<>();
        noCode.put("projectName", "缺少编码");
        assertThat(adapter.map(noCode).valid()).isFalse();
        assertThat(adapter.map(noCode).invalidReason()).contains("项目编码");

        Map<String, Object> noName = new LinkedHashMap<>();
        noName.put("projectCode", "P-3");
        assertThat(adapter.map(noName).valid()).isFalse();
        assertThat(adapter.map(noName).invalidReason()).contains("项目名称");
    }

    @Test
    @DisplayName("金额类型错误判为无效并给出原因")
    void shouldRejectInvalidAmount() {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("projectCode", "P-4");
        raw.put("projectName", "金额异常项目");
        raw.put("applyAmount", "一万");

        IntegratedProjectAdapter.CandidateMapping mapping = adapter.map(raw);

        assertThat(mapping.valid()).isFalse();
        assertThat(mapping.invalidReason()).contains("申请金额");
    }

    @Test
    @DisplayName("超长名称按列宽截断，超长编码判为无效")
    void shouldTruncateOverlongText() {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("projectCode", "P-5");
        raw.put("projectName", "长".repeat(260));
        IntegratedProjectAdapter.CandidateMapping mapping = adapter.map(raw);
        assertThat(mapping.valid()).isTrue();
        assertThat(mapping.candidate().getProjectName()).hasSize(200);

        Map<String, Object> longCode = new LinkedHashMap<>();
        longCode.put("projectCode", "C".repeat(60));
        longCode.put("projectName", "编码超长");
        assertThat(adapter.map(longCode).valid()).isFalse();
    }

    @Test
    @DisplayName("未提供更新时间时水位不推进，但项目本身有效")
    void shouldAllowMissingUpdatedAt() {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("projectCode", "P-6");
        raw.put("projectName", "无更新时间项目");

        IntegratedProjectAdapter.CandidateMapping mapping = adapter.map(raw);

        assertThat(mapping.valid()).isTrue();
        assertThat(mapping.updatedAt()).isNull();
    }
}
