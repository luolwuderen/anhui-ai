package cn.com.css.biz.service;

import cn.com.css.common.exception.BizException;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IndicatorTrialFileParserTest {

    private final IndicatorTrialFileParser parser = new IndicatorTrialFileParser();

    @Test
    void parsePlainText() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "材料.txt", "text/plain", "项目名称：测试项目".getBytes(StandardCharsets.UTF_8));

        IndicatorTrialFileParser.ParsedMaterial parsed = parser.parse(file);

        assertThat(parsed.fileName()).isEqualTo("材料.txt");
        assertThat(parsed.fileType()).isEqualTo("txt");
        assertThat(parsed.text()).contains("测试项目");
        assertThat(parsed.truncated()).isFalse();
    }

    @Test
    void parseDocxText() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (XWPFDocument doc = new XWPFDocument()) {
            doc.createParagraph().createRun().setText("专项债券项目申报材料");
            doc.write(out);
        }
        MockMultipartFile file = new MockMultipartFile(
                "file", "实施方案.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                out.toByteArray());

        IndicatorTrialFileParser.ParsedMaterial parsed = parser.parse(file);

        assertThat(parsed.text()).contains("专项债券项目申报材料");
        assertThat(parsed.fileType()).isEqualTo("docx");
    }

    @Test
    void rejectUnsupportedLegacyDoc() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "旧版.doc", "application/msword", new byte[] {1, 2, 3});

        assertThatThrownBy(() -> parser.parse(file))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("DOCX");
    }

    @Test
    void rejectEmptyFile() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "空.txt", "text/plain", new byte[0]);

        assertThatThrownBy(() -> parser.parse(file))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("选择");
    }
}
