package cn.com.css.biz.service;

import cn.com.css.biz.config.ReportPdfProperties;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class ReportPdfRendererTest {

    private final ReportPdfRenderer renderer = new ReportPdfRenderer(new ReportPdfProperties());

    @Test
    @DisplayName("正文渲染为 PDF 并逐页叠加水印与页码")
    void shouldRenderPdfWithWatermark() throws Exception {
        Assumptions.assumeTrue(renderer.isCjkFontAvailable(), "当前环境缺少中文字体");
        String html = "<div class=\"paper\"><h1>专项债券项目发行审核报告</h1>"
                + "<p>报告编号：RPT-2026-0301</p><p>项目名称：城东产业园区基础设施建设项目</p></div>";

        byte[] pdf = renderer.render(html,
                "RPT-2026-0301 · 内部审核 · 不得外传 · 张复核 · 2026-12-12 18:00");

        assertThat(new String(pdf, 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");
        try (PDDocument doc = PDDocument.load(pdf)) {
            assertThat(doc.getNumberOfPages()).isGreaterThanOrEqualTo(1);
            String text = new PDFTextStripper().getText(doc).replaceAll("\\s", "");
            assertThat(text).contains("专项债券项目发行审核报告");
            assertThat(text).contains("城东产业园区基础设施建设项目");
            assertThat(text).contains("RPT-2026-0301");
            assertThat(text).contains("内部审核·不得外传");
            assertThat(text).contains("张复核");
            assertThat(text).contains("第1页");
            assertThat(doc.getDocumentInformation().getTitle()).isEqualTo("专项债券项目发行审核报告");
        }
    }

    @Test
    @DisplayName("非严格 HTML（未闭合 br）也能规范化后转 PDF")
    void shouldNormalizeLooseHtml() {
        byte[] pdf = renderer.render("<div><p>第一行<br>第二行</p></div>", "RPT-2026-0001");

        assertThat(new String(pdf, 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");
    }

    @Test
    @DisplayName("签章图片叠加到末页且不增加页数")
    void shouldStampSealImage() throws Exception {
        byte[] pdf = renderer.render("<div class=\"paper\"><p>签章测试</p></div>", "RPT-2026-0002");
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        BufferedImage image = new BufferedImage(120, 120, BufferedImage.TYPE_INT_ARGB);
        ImageIO.write(image, "png", png);

        byte[] sealed = renderer.stampSeal(pdf, png.toByteArray());

        try (PDDocument before = PDDocument.load(pdf); PDDocument after = PDDocument.load(sealed)) {
            assertThat(after.getNumberOfPages()).isEqualTo(before.getNumberOfPages());
        }
        assertThat(sealed.length).isGreaterThan(pdf.length);
    }
}
