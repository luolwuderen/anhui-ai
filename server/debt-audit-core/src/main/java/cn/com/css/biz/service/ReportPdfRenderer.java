package cn.com.css.biz.service;

import cn.com.css.biz.config.ReportPdfProperties;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.util.Matrix;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Entities;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * 报告 PDF 渲染：把公文版式正文转为 PDF，并在每页叠加防伪水印与页码。
 * 水印内容为「报告编号 · 水印文案 · 操作人 · 时间」，签章图片由 {@link ReportSignService} 提供后叠加。
 */
@Component
public class ReportPdfRenderer {

    private static final Logger log = LoggerFactory.getLogger(ReportPdfRenderer.class);

    static final String FONT_FAMILY = "ReportCJK";

    private static final List<String> FONT_CANDIDATES = List.of(            "/Library/Fonts/Arial Unicode.ttf",
            "/System/Library/Fonts/Supplemental/Arial Unicode.ttf",
            "/usr/share/fonts/truetype/noto/NotoSansCJKsc-Regular.ttf",
            "/usr/share/fonts/truetype/noto/NotoSansSC-Regular.ttf",
            "/usr/share/fonts/truetype/wqy/wqy-microhei.ttf",
            "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf");

    private static final String WATERMARK_DRAFT_CSS =
            ".paper-watermark{display:none}";

    static {
        // openhtmltopdf 默认把解析明细打到 INFO，收敛为 WARN 避免每次出报告刷屏
        try {
            com.openhtmltopdf.util.XRLog.setLevel(com.openhtmltopdf.util.XRLog.LOAD,
                    java.util.logging.Level.WARNING);
            com.openhtmltopdf.util.XRLog.setLevel(com.openhtmltopdf.util.XRLog.MATCH,
                    java.util.logging.Level.WARNING);
            com.openhtmltopdf.util.XRLog.setLevel(com.openhtmltopdf.util.XRLog.GENERAL,
                    java.util.logging.Level.WARNING);
        } catch (Exception ignored) {
            // 日志级别调整失败不影响 PDF 生成
        }
    }

    private final ReportPdfProperties properties;

    public ReportPdfRenderer(ReportPdfProperties properties) {
        this.properties = properties;
    }

    /**
     * 正文 HTML → PDF，并叠加水印与页码。
     *
     * @param contentHtml 报告正文（模板渲染结果，可为非严格 HTML）
     * @param watermark   水印文案，如「RPT-2026-0301 · 内部审核 · 不得外传 · 张复核 · 2026-12-12 18:00」
     */
    public byte[] render(String contentHtml, String watermark) {
        File fontFile = resolveFont();
        String body = xhtml(contentHtml, fontFile == null ? "Helvetica" : FONT_FAMILY);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PdfRendererBuilder builder = new PdfRendererBuilder();
        builder.useFastMode();
        if (fontFile != null) {
            builder.useFont(fontFile, FONT_FAMILY);
        }
        builder.withHtmlContent(body, null);
        builder.toStream(out);
        try {
            builder.run();
        } catch (IOException e) {
            throw new IllegalStateException("报告 PDF 生成失败：" + e.getMessage(), e);
        }
        return stamp(out.toByteArray(), watermark, fontFile);
    }

    /**
     * 在 PDF 末页右下角叠加签章图片（PNG/JPEG）。
     */
    public byte[] stampSeal(byte[] pdf, byte[] sealImage) {
        if (pdf == null || sealImage == null || sealImage.length == 0) {
            return pdf;
        }
        try (PDDocument doc = PDDocument.load(pdf)) {
            PDPage page = doc.getPage(doc.getNumberOfPages() - 1);
            PDImageXObject image = PDImageXObject.createFromByteArray(doc, sealImage, "seal");
            float size = 108f;
            try (PDPageContentStream cs = new PDPageContentStream(doc, page,
                    PDPageContentStream.AppendMode.APPEND, true, true)) {
                PDExtendedGraphicsState gs = new PDExtendedGraphicsState();
                gs.setNonStrokingAlphaConstant(0.92f);
                cs.setGraphicsStateParameters(gs);
                cs.drawImage(image, page.getMediaBox().getWidth() - size - 52, 78, size, size);
            }
            return save(doc);
        } catch (IOException e) {
            throw new IllegalStateException("签章图片叠加失败：" + e.getMessage(), e);
        }
    }

    public boolean isCjkFontAvailable() {
        return resolveFont() != null;
    }

    private byte[] stamp(byte[] pdf, String watermark, File fontFile) {
        String raw = watermark == null || watermark.isBlank() ? "" : watermark.trim();
        try (PDDocument doc = PDDocument.load(pdf)) {
            PDDocumentInformation info = doc.getDocumentInformation();
            info.setTitle("专项债券项目发行审核报告");
            info.setSubject("专项债券项目 AI 智能审核报告");
            info.setCreator("专项债券项目 AI 智能审核平台");
            int total = doc.getNumberOfPages();
            PDFont font = embedFont(doc, fontFile);
            boolean cjk = font instanceof PDType0Font;
            // 无中文字体时降级为 ASCII 水印，避免标准字体编码异常导致整份 PDF 生成失败
            String text = cjk ? raw : raw.replaceAll("[^\\x20-\\x7E·]", " ");
            for (int i = 0; i < total; i++) {
                PDPage page = doc.getPage(i);
                PDRectangle box = page.getMediaBox();
                try (PDPageContentStream cs = new PDPageContentStream(doc, page,
                        PDPageContentStream.AppendMode.APPEND, true, true)) {
                    if (!text.isBlank()) {
                        drawWatermark(cs, font, text, box);
                    }
                    drawFooter(cs, font, i + 1, total, box, cjk);
                }
            }
            return save(doc);
        } catch (IOException e) {
            throw new IllegalStateException("PDF 水印叠加失败：" + e.getMessage(), e);
        }
    }

    private void drawWatermark(PDPageContentStream cs, PDFont font, String text, PDRectangle box)
            throws IOException {
        float fontSize = 15f;
        float textWidth = font.getStringWidth(text) / 1000f * fontSize;
        double angle = Math.toRadians(30);
        float centerX = box.getWidth() / 2;
        float centerY = box.getHeight() / 2;
        float startX = centerX - (float) (textWidth / 2 * Math.cos(angle));
        float startY = centerY - (float) (textWidth / 2 * Math.sin(angle));
        PDExtendedGraphicsState gs = new PDExtendedGraphicsState();
        gs.setNonStrokingAlphaConstant(0.11f);
        cs.setGraphicsStateParameters(gs);
        cs.setNonStrokingColor(new Color(27, 95, 174));
        cs.beginText();
        cs.setFont(font, fontSize);
        cs.setTextMatrix(Matrix.getRotateInstance(angle, startX, startY));
        cs.showText(text);
        cs.endText();
    }

    private void drawFooter(PDPageContentStream cs, PDFont font, int pageNo, int total, PDRectangle box,
                            boolean cjk) throws IOException {
        String footer = cjk
                ? "第 " + pageNo + " 页 / 共 " + total + " 页 · 电子文件与系统留痕一致方为有效"
                : "Page " + pageNo + " / " + total;
        float fontSize = 7.5f;
        float width = font.getStringWidth(footer) / 1000f * fontSize;
        PDExtendedGraphicsState gs = new PDExtendedGraphicsState();
        gs.setNonStrokingAlphaConstant(0.55f);
        cs.setGraphicsStateParameters(gs);
        cs.setNonStrokingColor(new Color(75, 85, 99));
        cs.beginText();
        cs.setFont(font, fontSize);
        cs.setTextMatrix(Matrix.getTranslateInstance((box.getWidth() - width) / 2, 26));
        cs.showText(footer);
        cs.endText();
    }

    private PDFont embedFont(PDDocument doc, File fontFile) throws IOException {
        if (fontFile != null) {
            // 子集嵌入，避免 Arial Unicode 等大字体导致 PDF 体积膨胀
            try (java.io.InputStream in = new java.io.FileInputStream(fontFile)) {
                return PDType0Font.load(doc, in, true);
            }
        }
        return PDType1Font.HELVETICA;
    }

    private byte[] save(PDDocument doc) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        doc.save(out);
        return out.toByteArray();
    }

    /**
     * 用 jsoup 把正文规范为严格 XHTML（openhtmltopdf 仅接受良构 XML），并注入公文版式 CSS。
     */
    private String xhtml(String contentHtml, String family) {
        Document fragment = Jsoup.parseBodyFragment(contentHtml == null ? "" : contentHtml);
        fragment.outputSettings()
                .syntax(Document.OutputSettings.Syntax.xml)
                .escapeMode(Entities.EscapeMode.xhtml)
                .charset(java.nio.charset.StandardCharsets.UTF_8)
                .prettyPrint(false);
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<html xmlns=\"http://www.w3.org/1999/xhtml\" lang=\"zh-CN\"><head>"
                + "<meta http-equiv=\"Content-Type\" content=\"text/html; charset=UTF-8\"/>"
                + "<title>专项债券项目发行审核报告</title><style>" + paperCss(family) + "</style></head>"
                + "<body>" + fragment.body().html() + "</body></html>";
    }

    private String paperCss(String family) {
        return "@page{size:A4;margin:18mm 16mm}"
                + "body{font-family:'" + family + "';font-size:13px;color:#1a1a1a;margin:0}"
                + WATERMARK_DRAFT_CSS
                + ".paper{padding:0;max-width:none;margin:0;position:relative}"
                + ".paper-watermark{display:none}"
                + ".paper h1{font-size:22px;text-align:center;letter-spacing:3px;margin:0 0 6px;font-weight:700}"
                + ".paper .doc-sub{text-align:center;font-size:12.5px;color:#4b5563;letter-spacing:2px;margin:0 0 6px}"
                + ".paper .doc-no{text-align:center;font-size:11px;color:#6b7280;margin:0 0 16px}"
                + ".paper h2{font-size:14px;margin:16px 0 8px;font-weight:700;page-break-after:avoid}"
                + ".paper p{font-size:12.5px;line-height:1.9;text-indent:2em;margin:0 0 6px}"
                + ".paper table{width:100%;border-collapse:collapse;font-size:10.5px;margin:6px 0 12px}"
                + ".paper table th{background:#f2f5fa;border:1px solid #b9c4d4;padding:5px 6px;"
                + "font-weight:700;text-align:left}"
                + ".paper table td{border:1px solid #cfd8e5;padding:5px 6px;vertical-align:top;line-height:1.6}"
                + ".paper thead{display:table-header-group}"
                + ".paper tr{page-break-inside:avoid}"
                + ".paper .sign{text-align:right;line-height:2;font-size:12px}"
                + ".paper .rpt-trace p{text-indent:0;font-size:11.5px;line-height:1.8}"
                + ".paper .stamp{position:absolute;right:6px;bottom:120px;width:104px;height:104px;"
                + "border:3px solid #bf3a2b;border-radius:50%;text-align:center;"
                + "color:#bf3a2b;font-size:10px;line-height:1.5;font-weight:700;letter-spacing:1px}";
    }

    private File resolveFont() {
        String configured = properties.getPdfFontPath();
        if (configured != null && !configured.isBlank()) {
            File file = new File(configured.trim());
            if (file.isFile()) {
                return file;
            }
            log.warn("配置的报告 PDF 字体不可用：{}，将按内置候选探测", configured);
        }
        for (String path : FONT_CANDIDATES) {
            File file = new File(path);
            if (file.isFile()) {
                return file;
            }
        }
        log.warn("未找到可用中文字体，报告 PDF 中文可能无法显示；请配置 app.report.pdf-font-path");
        return null;
    }
}
