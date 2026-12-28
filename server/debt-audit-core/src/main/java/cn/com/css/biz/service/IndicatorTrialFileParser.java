package cn.com.css.biz.service;

import cn.com.css.common.exception.BizException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/**
 * 指标“上传本地材料试提取”的轻量文档文本解析器。
 *
 * <p>文件只在本次请求内解析，不落材料库、不写指标值；支持常见可复制文本的
 * PDF / DOCX / XLSX / XLS 与纯文本。扫描件、旧版 DOC 等无法直接取文本的格式
 * 明确报错并提示转换，不伪造 OCR 结果。
 */
@Component
public class IndicatorTrialFileParser {

    /** 控制送入模型的材料长度，超长只保留前部文本，结果消息中明确提示截断。 */
    public static final int MAX_TEXT_CHARS = 20_000;

    private static final Set<String> TEXT_EXTENSIONS =
            Set.of("txt", "md", "markdown", "csv", "json", "log", "xml", "html", "htm");

    public ParsedMaterial parse(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择要上传的本地材料");
        }
        String originalName = file.getOriginalFilename();
        String extension = extension(originalName);
        if (extension.isBlank()) {
            throw new BizException("无法识别文件类型，请上传 PDF、DOCX、XLSX 或文本文件");
        }

        try {
            String rawText = switch (extension) {
                case "pdf" -> extractPdf(file.getBytes());
                case "docx" -> extractDocx(file.getBytes());
                case "xlsx", "xls" -> extractExcel(file.getBytes());
                default -> {
                    if (TEXT_EXTENSIONS.contains(extension)) {
                        yield new String(file.getBytes(), StandardCharsets.UTF_8);
                    }
                    if ("doc".equals(extension)) {
                        throw new BizException("暂不支持旧版 DOC，请另存为 DOCX 或 PDF 后上传");
                    }
                    throw new BizException("仅支持 PDF、DOCX、XLSX、XLS、TXT、MD、CSV 等可解析材料");
                }
            };

            String normalized = normalize(rawText);
            if (normalized.isBlank()) {
                throw new BizException("未从文件中解析到可提取文本；扫描件请先进行 OCR 或上传可复制文本版本");
            }

            int fullLength = normalized.length();
            boolean truncated = fullLength > MAX_TEXT_CHARS;
            String text = truncated ? normalized.substring(0, MAX_TEXT_CHARS) : normalized;
            return new ParsedMaterial(safeName(originalName), extension, text, fullLength, truncated);
        } catch (BizException e) {
            throw e;
        } catch (IOException e) {
            throw new BizException("材料解析失败：" + e.getMessage());
        } catch (Exception e) {
            throw new BizException("材料解析失败，请确认文件未损坏且格式正确：" + e.getMessage());
        }
    }

    private String extractPdf(byte[] bytes) throws IOException {
        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(bytes))) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            return stripper.getText(document);
        }
    }

    private String extractDocx(byte[] bytes) throws IOException {
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(bytes));
             XWPFWordExtractor extractor = new XWPFWordExtractor(document)) {
            return extractor.getText();
        }
    }

    private String extractExcel(byte[] bytes) throws IOException {
        DataFormatter formatter = new DataFormatter();
        StringBuilder text = new StringBuilder();
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            for (int sheetIndex = 0; sheetIndex < workbook.getNumberOfSheets(); sheetIndex++) {
                Sheet sheet = workbook.getSheetAt(sheetIndex);
                text.append("【").append(sheet.getSheetName()).append("】\n");
                for (Row row : sheet) {
                    boolean hasCell = false;
                    for (Cell cell : row) {
                        String value = formatter.formatCellValue(cell);
                        if (value != null && !value.isBlank()) {
                            if (hasCell) {
                                text.append(" | ");
                            }
                            text.append(value.trim());
                            hasCell = true;
                        }
                    }
                    if (hasCell) {
                        text.append('\n');
                    }
                }
            }
        }
        return text.toString();
    }

    private String normalize(String text) {
        if (text == null) {
            return "";
        }
        return text.replace('\u0000', ' ').replace("\r\n", "\n").replace('\r', '\n').trim();
    }

    private String extension(String fileName) {
        if (fileName == null) {
            return "";
        }
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private String safeName(String fileName) {
        return fileName == null || fileName.isBlank() ? "本地上传材料" : fileName;
    }

    /** 解析后的文本与长度信息；text 在超长时仅保留前 {@link #MAX_TEXT_CHARS} 字。 */
    public record ParsedMaterial(String fileName, String fileType, String text,
                                  int fullLength, boolean truncated) {
    }
}
