package cn.com.css.biz.service;

import cn.com.css.biz.dto.ProjectImportRow;
import cn.com.css.common.exception.BizException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProjectExcelParserTest {

    private final ProjectExcelParser parser = new ProjectExcelParser();

    @Test
    @DisplayName("CSV：解析有效行与缺少必填列的行")
    void shouldParseCsvRowsAndValidateRequiredColumns() {
        String csv = "\uFEFF项目编码,项目名称,申报单位,申请金额（万元）,项目类型,资金投向领域,区划,申报批次,债券期限\n"
                + "3401002026009,片区路网改造工程,市交通局,\"33,000\",市政基础设施,交通基础设施领域,市本级,发行申报·2026年第4批次, 20年（含建设期2年） \n"
                + "3401002026012,缺少金额项目,市教育局,,社会事业,社会事业领域,市本级,需求申报·2026年第3批次\n";
        MockMultipartFile file = new MockMultipartFile("file", "projects.csv", "text/csv",
                csv.getBytes(StandardCharsets.UTF_8));

        List<ProjectImportRow> rows = parser.parse(file);

        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).getValid()).isTrue();
        assertThat(rows.get(0).getApplyAmount()).isEqualByComparingTo("33000");
        assertThat(rows.get(0).getBondTerm()).isEqualTo("20年（含建设期2年）");
        assertThat(rows.get(1).getValid()).isFalse();
        assertThat(rows.get(1).getReason()).contains("申请金额");
    }

    @Test
    @DisplayName("不支持的格式直接提示")
    void shouldRejectUnsupportedFormat() {
        MockMultipartFile file = new MockMultipartFile("file", "projects.txt", "text/plain",
                "test".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> parser.parse(file))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("仅支持");
    }
}
