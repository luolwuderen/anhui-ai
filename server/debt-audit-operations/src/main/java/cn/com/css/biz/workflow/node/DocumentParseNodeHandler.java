package cn.com.css.biz.workflow.node;

import cn.com.css.biz.ai.component.DocumentParseClient;
import cn.com.css.biz.dto.DocumentParseResult;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.engine.WorkflowNodeHandler;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 文档解析节点（OCR / 解析共用）：调用独立文档解析服务，完成 OCR、版面、表格与印章识别。
 *
 * <p>未接入解析服务、缺少文件地址或调用失败时只标注降级原因，不编造页数、置信度与正文；
 * 单个文件失败不影响其余文件，全部失败时 parsed=false。正文超过 2 万字只保留前 2 万字并标注 textTruncated。
 */
@Component
public class DocumentParseNodeHandler implements WorkflowNodeHandler {

    /** 解析方式标注：真实解析服务 */
    public static final String METHOD_REAL = "REAL";
    /** 解析方式标注：未执行真实解析 */
    public static final String METHOD_UNAVAILABLE = "UNAVAILABLE";

    private final DocumentParseClient parseClient;

    public DocumentParseNodeHandler(DocumentParseClient parseClient) {
        this.parseClient = parseClient;
    }

    @Override
    public Set<String> types() {
        return Set.of(WorkflowNodeTypes.OCR, WorkflowNodeTypes.PARSE);
    }

    @Override
    public String label() {
        return "文档解析";
    }

    @Override
    public String description() {
        return "调用文档解析服务完成 OCR、版面、表格与印章识别，产出正文与文档信息";
    }

    @Override
    public Set<String> consumes() {
        return Set.of("files");
    }

    @Override
    public Set<String> produces() {
        return Set.of("text", "documents");
    }

    @Override
    public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input, Map<String, Object> context) {
        boolean ocr = WorkflowNodeTypes.OCR.equals(node.getType());
        String label = ocr ? "OCR" : "解析";
        Map<String, Object> output = NodeSupport.passthrough(input);
        List<Map<String, Object>> files = NodeSupport.files(input);
        if (files.isEmpty()) {
            return unavailable(output, "入参未提供待" + label + "文件（files / fileUrl），未执行" + label);
        }
        if (!parseClient.isConfigured()) {
            return unavailable(output, "未接入文档解析服务（app.ai.parse.base-url 为空），未执行" + label);
        }

        List<Map<String, Object>> documents = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        int pageCount = 0;
        int tableCount = 0;
        int stampCount = 0;
        int textLength = 0;
        double confidenceSum = 0;
        int confidenceCount = 0;
        for (Map<String, Object> file : files) {
            String fileName = NodeSupport.text(file.get("fileName"));
            String fileUrl = NodeSupport.text(file.get("fileUrl"));
            if (fileUrl == null) {
                errors.add(fileName + "：缺少文件地址，无法调用解析服务");
                continue;
            }
            String fileType = NodeSupport.text(file.get("fileType"));
            String route = ocr ? "OCR" : NodeSupport.text(file.get("parseRoute"));
            try {
                DocumentParseResult result = parseClient.parse(fileUrl, fileName, fileType, route);
                Map<String, Object> document = new LinkedHashMap<>();
                document.put("fileName", fileName);
                document.put("fileType", fileType);
                document.put("parseRoute", route);
                document.put("pageCount", nz(result.getPageCount()));
                document.put("tableCount", nz(result.getTableCount()));
                document.put("stampCount", nz(result.getStampCount()));
                document.put("textLength", nz(result.getTextLength()));
                document.put("confidence", result.getConfidence());
                document.put("textPreview", NodeSupport.preview(result.getText()));
                documents.add(document);

                pageCount += nz(result.getPageCount());
                tableCount += nz(result.getTableCount());
                stampCount += nz(result.getStampCount());
                textLength += nz(result.getTextLength());
                if (result.getConfidence() != null) {
                    confidenceSum += result.getConfidence().doubleValue();
                    confidenceCount++;
                }
                String content = NodeSupport.text(result.getText());
                if (content != null) {
                    if (text.length() > 0) {
                        text.append("\n\n");
                    }
                    text.append(content);
                }
            } catch (RuntimeException e) {
                errors.add(fileName + "：" + e.getMessage());
            }
        }

        if (documents.isEmpty()) {
            return unavailable(output, "文档" + label + "服务调用全部失败：" + String.join("；", errors));
        }
        String merged = text.toString();
        boolean truncated = merged.length() > NodeSupport.MAX_TEXT_CHARS;
        output.put("parsed", true);
        output.put("parseMethod", METHOD_REAL);
        output.put("documents", documents);
        output.put("fileCount", documents.size());
        output.put("docName", documents.get(0).get("fileName"));
        output.put("pageCount", pageCount);
        output.put("tableCount", tableCount);
        output.put("stampCount", stampCount);
        output.put("textLength", textLength);
        if (confidenceCount > 0) {
            output.put("confidence", BigDecimal.valueOf(confidenceSum / confidenceCount)
                    .setScale(4, RoundingMode.HALF_UP));
        }
        if (!merged.isBlank()) {
            output.put("text", NodeSupport.truncate(merged, NodeSupport.MAX_TEXT_CHARS));
            output.put("textTruncated", truncated);
        }
        if (errors.isEmpty()) {
            output.put("degraded", false);
            output.put("message", "真实" + label + "完成：文件 " + documents.size() + " 个，共 "
                    + pageCount + " 页，表格 " + tableCount + " 张，印章 " + stampCount + " 处");
        } else {
            output.put("degraded", true);
            output.put("message", "部分文件" + label + "失败：" + String.join("；", errors));
        }
        return output;
    }

    private Map<String, Object> unavailable(Map<String, Object> output, String reason) {
        output.put("parsed", false);
        output.put("parseMethod", METHOD_UNAVAILABLE);
        output.put("documents", List.of());
        output.put("fileCount", 0);
        output.put("degraded", true);
        output.put("message", reason);
        return output;
    }

    private int nz(Integer value) {
        return value == null ? 0 : value;
    }
}
