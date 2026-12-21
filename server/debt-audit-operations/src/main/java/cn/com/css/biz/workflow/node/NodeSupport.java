package cn.com.css.biz.workflow.node;

import cn.com.css.biz.entity.BizKbLib;
import cn.com.css.biz.service.KbService;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.common.exception.BizException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 业务节点处理器共用的入参归一化与配置读取工具。
 *
 * <p>入参约定（上游节点输出会逐字段合并到下游入参）：
 * <ul>
 *   <li>项目：projectId / projectCode / projectName；</li>
 *   <li>材料：files = [{fileUrl, fileName, fileType, parseRoute}]，或单文件 fileUrl + fileName；</li>
 *   <li>正文：text / content（解析节点输出，超长时截断并标注 textTruncated）；</li>
 *   <li>检索：query / question；</li>
 *   <li>汇总：branches = [{from, output}]（由引擎在结果聚合节点注入）。</li>
 * </ul>
 */
final class NodeSupport {

    /** 节点输出正文上限：完整正文已在知识库留档，运行追踪只保留前 2 万字，避免追踪 JSON 过大 */
    static final int MAX_TEXT_CHARS = 20_000;
    /** 单节点最多处理的文件数，避免一次运行长时间占用解析服务 */
    static final int MAX_FILES = 10;
    /** 单条片段预览长度 */
    private static final int PREVIEW_CHARS = 300;

    static final String FILE_UNKNOWN = "UNKNOWN";

    private NodeSupport() {
    }

    /** 复制上游入参作为本节点输出基底，保证项目、正文等上下文继续向下传递。 */
    static Map<String, Object> passthrough(Map<String, Object> input) {
        return input == null ? new LinkedHashMap<>() : new LinkedHashMap<>(input);
    }

    static String text(Object value) {
        if (value == null) {
            return null;
        }
        String result = String.valueOf(value).trim();
        return result.isEmpty() ? null : result;
    }

    static String firstText(Map<String, Object> source, String... keys) {
        if (source == null) {
            return null;
        }
        for (String key : keys) {
            String value = text(source.get(key));
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    static String config(WorkflowNode node, String key) {
        return node.getConfig() == null ? null : text(node.getConfig().get(key));
    }

    static Integer configInt(WorkflowNode node, String key) {
        Object value = node.getConfig() == null ? null : node.getConfig().get(key);
        if (value instanceof Number number) {
            return number.intValue();
        }
        String raw = text(value);
        if (raw == null) {
            return null;
        }
        try {
            return Integer.valueOf(raw);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static boolean configBool(WorkflowNode node, String key, boolean defaultValue) {
        Object value = node.getConfig() == null ? null : node.getConfig().get(key);
        if (value instanceof Boolean bool) {
            return bool;
        }
        String raw = text(value);
        if (raw == null) {
            return defaultValue;
        }
        return "true".equalsIgnoreCase(raw) || "1".equals(raw) || "yes".equalsIgnoreCase(raw);
    }

    static Long longValue(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        String raw = text(value);
        if (raw == null) {
            return null;
        }
        try {
            return Long.valueOf(raw);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static int intValue(Object value, int defaultValue) {
        Long parsed = longValue(value);
        return parsed == null ? defaultValue : parsed.intValue();
    }

    /** 归一化材料文件列表：兼容 files 数组、字符串数组与单文件入参，统一补齐 fileType / parseRoute。 */
    static List<Map<String, Object>> files(Map<String, Object> input) {
        List<Map<String, Object>> files = new ArrayList<>();
        Object raw = input == null ? null : input.get("files");
        if (raw instanceof List<?> list) {
            for (Object item : list) {
                if (files.size() >= MAX_FILES) {
                    break;
                }
                Map<String, Object> file = file(item);
                if (file != null) {
                    files.add(file);
                }
            }
        }
        if (files.isEmpty()) {
            Map<String, Object> single = new LinkedHashMap<>();
            single.put("fileUrl", input == null ? null : input.get("fileUrl"));
            single.put("fileName", input == null ? null : input.get("fileName"));
            single.put("fileType", input == null ? null : input.get("fileType"));
            Map<String, Object> file = file(single);
            if (file != null) {
                files.add(file);
            }
        }
        return files;
    }

    static Map<String, Object> file(Object item) {
        if (item instanceof String raw) {
            String value = text(raw);
            if (value == null) {
                return null;
            }
            Map<String, Object> map = new LinkedHashMap<>();
            if (value.startsWith("http://") || value.startsWith("https://") || value.startsWith("/")) {
                map.put("fileUrl", value);
            } else {
                map.put("fileName", value);
            }
            return normalizeFile(map);
        }
        if (!(item instanceof Map<?, ?> rawMap)) {
            return null;
        }
        Map<String, Object> map = new LinkedHashMap<>();
        rawMap.forEach((key, value) -> {
            if (key != null) {
                map.put(String.valueOf(key), value);
            }
        });
        return normalizeFile(map);
    }

    static Map<String, Object> normalizeFile(Map<String, Object> source) {
        String fileUrl = firstText(source, "fileUrl", "url", "path");
        String fileName = firstText(source, "fileName", "name", "docName");
        if (fileUrl == null && fileName == null) {
            return null;
        }
        if (fileName == null) {
            fileName = fileNameFromUrl(fileUrl);
        }
        String fileType = text(source.get("fileType"));
        fileType = fileType == null ? fileType(fileName) : fileType.toUpperCase(Locale.ROOT);
        String route = text(source.get("parseRoute"));
        route = route == null ? parseRoute(fileName, fileType) : route.toUpperCase(Locale.ROOT);
        Map<String, Object> file = new LinkedHashMap<>();
        file.put("fileName", fileName);
        if (fileUrl != null) {
            file.put("fileUrl", fileUrl);
        }
        file.put("fileType", fileType);
        file.put("parseRoute", route);
        return file;
    }

    /** 按扩展名归类文件类型，无法识别时返回 UNKNOWN，由调用方决定是否人工指定。 */
    static String fileType(String fileName) {
        if (fileName == null) {
            return FILE_UNKNOWN;
        }
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".pdf")) {
            return "PDF";
        }
        if (lower.endsWith(".doc") || lower.endsWith(".docx")) {
            return "DOCX";
        }
        if (lower.endsWith(".xls") || lower.endsWith(".xlsx")) {
            return "XLSX";
        }
        if (lower.endsWith(".ofd")) {
            return "OFD";
        }
        if (lower.matches(".*\\.(png|jpg|jpeg|tif|tiff|bmp)$")) {
            return "IMAGE";
        }
        return FILE_UNKNOWN;
    }

    /** 解析路由：PDF 按是否扫描件分流 OCR / 文本层，其余按文件类型直连对应解析通道。 */
    static String parseRoute(String fileName, String fileType) {
        if ("PDF".equals(fileType)) {
            return fileName != null && (fileName.contains("扫描件") || fileName.contains("批复"))
                    ? "OCR" : "TEXT_LAYER";
        }
        return FILE_UNKNOWN.equals(fileType) ? FILE_UNKNOWN : fileType;
    }

    static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }

    static String preview(String value) {
        return truncate(value, PREVIEW_CHARS);
    }

    /** 逗号、顿号、分号、空白分隔的配置项拆分为去重列表。 */
    static List<String> tokens(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        String[] parts = raw.split("[,，;；\\s]+");
        LinkedHashSet<String> values = new LinkedHashSet<>();
        for (String part : parts) {
            String value = part.trim();
            if (!value.isEmpty()) {
                values.add(value);
            }
        }
        return new ArrayList<>(values);
    }

    /**
     * 解析节点配置的知识库标识：支持库 ID 或库名称，库不存在时抛出业务异常，避免静默改为全库检索。
     */
    static Long resolveLibId(KbService kbService, String keyword) {
        Long id = longValue(keyword);
        if (id != null) {
            return id;
        }
        return kbService.libs().stream()
                .filter(lib -> keyword.equals(lib.getName()))
                .map(BizKbLib::getId)
                .findFirst()
                .orElseThrow(() -> new BizException("知识库不存在：" + keyword));
    }

    private static String fileNameFromUrl(String fileUrl) {
        if (fileUrl == null) {
            return null;
        }
        int index = fileUrl.lastIndexOf('/');
        String name = index >= 0 && index + 1 < fileUrl.length() ? fileUrl.substring(index + 1) : fileUrl;
        return text(name);
    }
}
