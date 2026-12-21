package cn.com.css.biz.workflow.node;

import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodePolicies;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.engine.WorkflowNodeHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 文件读取节点：把上游材料清单落成真实可读内容，供解析、知识入库等下游节点使用。
 *
 * <p>读取来源：http/https 地址直接下载；本地路径仅允许读取 {@code app.workflow.file-root}
 * 配置根目录内的文件，未配置根目录时拒绝本地读取，避免流程配置越权读取服务器文件。
 * 每个文件回传字节数、SHA-256 与读取方式；文本类文件（txt/md/csv/json 等）同时输出正文，
 * 其它格式只读取字节，正文留给解析节点。单个文件失败不影响其余文件，失败原因逐条回传，不补造内容。
 */
@Component
public class FileReadNodeHandler implements WorkflowNodeHandler {

    /** 单文件读取上限，避免一次运行把大文件读入内存 */
    static final long MAX_BYTES = 50L * 1024 * 1024;
    private static final int HTTP_TIMEOUT_MS = 30_000;

    /** 可直接按 UTF-8 解析正文的文本类扩展名 */
    private static final Set<String> TEXT_EXTENSIONS = Set.of(
            "txt", "md", "markdown", "csv", "json", "log", "xml", "yml", "yaml", "html", "htm");

    private final String fileRoot;
    private final HttpClient client;

    public FileReadNodeHandler(@Value("${app.workflow.file-root:}") String fileRoot) {
        this.fileRoot = fileRoot == null ? "" : fileRoot.trim();
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(HTTP_TIMEOUT_MS))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Override
    public Set<String> types() {
        return Set.of(WorkflowNodeTypes.FILE);
    }

    @Override
    public String label() {
        return "文件读取";
    }

    @Override
    public String description() {
        return "读取 http/https 材料或受限本地目录文件，产出可解析的正文文本";
    }

    @Override
    public Set<String> consumes() {
        return Set.of("files");
    }

    @Override
    public Set<String> produces() {
        return Set.of("text");
    }

    @Override
    public String defaultPolicy() {
        return WorkflowNodePolicies.SKIP;
    }

    @Override
    public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input, Map<String, Object> context) {
        Map<String, Object> output = NodeSupport.passthrough(input);
        List<Map<String, Object>> files = NodeSupport.files(input);
        if (files.isEmpty()) {
            output.put("files", List.of());
            output.put("fileCount", 0);
            output.put("readCount", 0);
            output.put("failedCount", 0);
            output.put("totalBytes", 0L);
            output.put("degraded", true);
            output.put("message", "入参未提供待读取文件（files / fileUrl），未执行文件读取");
            return output;
        }

        List<Map<String, Object>> read = new ArrayList<>(files.size());
        List<String> errors = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        long totalBytes = 0;
        int readCount = 0;
        int failedCount = 0;
        int httpCount = 0;
        int localCount = 0;
        for (Map<String, Object> file : files) {
            Map<String, Object> entry = new LinkedHashMap<>(file);
            String fileName = NodeSupport.text(file.get("fileName"));
            String fileUrl = NodeSupport.text(file.get("fileUrl"));
            if (fileUrl == null) {
                entry.put("readable", false);
                entry.put("readError", "缺少文件地址，无法读取");
                failedCount++;
                errors.add((fileName == null ? "未命名文件" : fileName) + "：缺少文件地址");
                read.add(entry);
                continue;
            }
            try {
                byte[] bytes;
                if (isRemote(fileUrl)) {
                    bytes = download(fileUrl);
                    entry.put("readMethod", "HTTP");
                    httpCount++;
                } else {
                    Path path = resolveLocal(fileUrl);
                    bytes = Files.readAllBytes(path);
                    entry.put("readMethod", "LOCAL");
                    entry.put("localPath", path.toString());
                    localCount++;
                }
                if (bytes.length > MAX_BYTES) {
                    throw new IllegalStateException("文件超过单文件读取上限 " + (MAX_BYTES / 1024 / 1024) + "MB");
                }
                totalBytes += bytes.length;
                readCount++;
                entry.put("readable", true);
                entry.put("fileSize", bytes.length);
                entry.put("sha256", sha256(bytes));
                if (isTextFile(fileName)) {
                    String content = new String(bytes, StandardCharsets.UTF_8);
                    if (content.startsWith("\uFEFF")) {
                        content = content.substring(1);
                    }
                    entry.put("textLength", content.length());
                    entry.put("textPreview", NodeSupport.preview(content));
                    appendText(text, content);
                }
            } catch (RuntimeException | IOException e) {
                failedCount++;
                String reason = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                entry.put("readable", false);
                entry.put("readError", reason);
                errors.add((fileName == null ? fileUrl : fileName) + "：" + reason);
            }
            read.add(entry);
        }

        output.put("files", read);
        output.put("fileCount", read.size());
        output.put("readCount", readCount);
        output.put("failedCount", failedCount);
        output.put("totalBytes", totalBytes);
        if (text.length() > 0) {
            output.put("text", text.toString());
        }
        output.put("degraded", failedCount > 0 || readCount == 0);
        StringBuilder message = new StringBuilder("文件读取完成：共 ").append(read.size())
                .append(" 个，成功 ").append(readCount).append(" 个，失败 ").append(failedCount)
                .append(" 个，合计 ").append(totalBytes).append(" 字节（HTTP ").append(httpCount)
                .append(" / 本地 ").append(localCount).append("）");
        if (!errors.isEmpty()) {
            message.append("；失败原因：").append(String.join("；", errors));
        }
        output.put("message", message.toString());
        return output;
    }

    private boolean isRemote(String fileUrl) {
        return fileUrl.startsWith("http://") || fileUrl.startsWith("https://");
    }

    private byte[] download(String fileUrl) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(fileUrl))
                .timeout(Duration.ofMillis(HTTP_TIMEOUT_MS))
                .GET()
                .build();
        HttpResponse<byte[]> response;
        try {
            response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("文件下载被中断", e);
        } catch (IOException e) {
            throw new IllegalStateException("文件下载失败：" + e.getMessage(), e);
        }
        if (response.statusCode() != 200) {
            throw new IllegalStateException("文件下载返回 HTTP " + response.statusCode());
        }
        return response.body();
    }

    /**
     * 本地路径解析：相对路径按配置根目录解析，绝对路径同样必须落在根目录内；
     * 未配置根目录时直接拒绝，避免流程配置读取任意服务器文件。
     */
    private Path resolveLocal(String fileUrl) throws IOException {
        if (fileRoot.isEmpty()) {
            throw new IllegalStateException("未配置 app.workflow.file-root，仅支持 http/https 文件地址");
        }
        Path root = Path.of(fileRoot).toRealPath();
        Path raw = fileUrl.startsWith("file://") ? Path.of(URI.create(fileUrl)) : Path.of(fileUrl);
        Path target = raw.isAbsolute() ? raw : root.resolve(raw);
        Path real = target.toRealPath();
        if (!real.startsWith(root)) {
            throw new IllegalStateException("文件不在允许读取的根目录内：" + real);
        }
        return real;
    }

    private boolean isTextFile(String fileName) {
        if (fileName == null) {
            return false;
        }
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot + 1 >= fileName.length()) {
            return false;
        }
        return TEXT_EXTENSIONS.contains(fileName.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    /** 正文合并：多文件按空行分隔，总量控制在节点正文上限内，超出部分截断。 */
    private void appendText(StringBuilder text, String content) {
        if (text.length() >= NodeSupport.MAX_TEXT_CHARS) {
            return;
        }
        if (text.length() > 0) {
            text.append("\n\n");
        }
        text.append(content);
        if (text.length() > NodeSupport.MAX_TEXT_CHARS) {
            text.setLength(NodeSupport.MAX_TEXT_CHARS);
        }
    }

    private String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("当前 JDK 不支持 SHA-256", e);
        }
    }
}
