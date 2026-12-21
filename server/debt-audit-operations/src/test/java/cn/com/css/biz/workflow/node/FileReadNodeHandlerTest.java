package cn.com.css.biz.workflow.node;

import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 文件读取节点单测：真实读本地文件、根目录越权拒绝、未配置根目录与缺少地址的降级口径。
 */
class FileReadNodeHandlerTest {

    @TempDir
    Path root;

    @Test
    @DisplayName("读取节点：本地文本文件真实读取字节与摘要并输出正文")
    void readsLocalTextFile() throws IOException {
        Path file = root.resolve("实施方案.txt");
        Files.writeString(file, "专项债券资金用于雨污分流改造工程。", StandardCharsets.UTF_8);
        FileReadNodeHandler handler = new FileReadNodeHandler(root.toString());

        Map<String, Object> output = handler.handle(node(), input("实施方案.txt"), Map.of());

        assertThat(output).containsEntry("fileCount", 1)
                .containsEntry("readCount", 1)
                .containsEntry("failedCount", 0)
                .containsEntry("degraded", false);
        assertThat((Long) output.get("totalBytes")).isPositive();
        assertThat((String) output.get("text")).contains("专项债券资金");
        Map<String, Object> read = map(((List<?>) output.get("files")).get(0));
        assertThat(read).containsEntry("readable", true).containsEntry("readMethod", "LOCAL");
        assertThat((String) read.get("sha256")).hasSize(64);
        assertThat(read).containsKey("localPath");
    }

    @Test
    @DisplayName("读取节点：根目录外文件拒绝读取并如实标注失败原因")
    void rejectsFileOutsideRoot() throws IOException {
        Path outside = Files.createTempFile("workflow-outside-", ".txt");
        try {
            Files.writeString(outside, "越权文件", StandardCharsets.UTF_8);
            FileReadNodeHandler handler = new FileReadNodeHandler(root.toString());

            Map<String, Object> output = handler.handle(node(), input(outside.toString()), Map.of());

            assertThat(output).containsEntry("readCount", 0)
                    .containsEntry("failedCount", 1)
                    .containsEntry("degraded", true);
            Map<String, Object> read = map(((List<?>) output.get("files")).get(0));
            assertThat(read).containsEntry("readable", false);
            assertThat((String) read.get("readError")).contains("不在允许读取的根目录内");
        } finally {
            Files.deleteIfExists(outside);
        }
    }

    @Test
    @DisplayName("读取节点：未配置本地根目录时拒绝本地路径，仅允许 HTTP 地址")
    void rejectsLocalWhenRootNotConfigured() {
        FileReadNodeHandler handler = new FileReadNodeHandler("");

        Map<String, Object> output = handler.handle(node(), input("a.txt"), Map.of());

        assertThat(output).containsEntry("readCount", 0).containsEntry("failedCount", 1);
        Map<String, Object> read = map(((List<?>) output.get("files")).get(0));
        assertThat((String) read.get("readError")).contains("未配置 app.workflow.file-root");
    }

    @Test
    @DisplayName("读取节点：入参没有文件时不发起读取")
    void skipsWhenNoFiles() {
        FileReadNodeHandler handler = new FileReadNodeHandler(root.toString());

        Map<String, Object> output = handler.handle(node(), Map.of(), Map.of());

        assertThat(output).containsEntry("fileCount", 0)
                .containsEntry("readCount", 0)
                .containsEntry("degraded", true);
        assertThat((String) output.get("message")).contains("未提供待读取文件");
    }

    private WorkflowNode node() {
        WorkflowNode node = new WorkflowNode();
        node.setId("f1");
        node.setType(WorkflowNodeTypes.FILE);
        node.setName("文件读取");
        return node;
    }

    private Map<String, Object> input(String fileUrl) {
        Map<String, Object> file = new LinkedHashMap<>();
        file.put("fileName", fileUrl.endsWith(".txt") ? "实施方案.txt" : fileUrl);
        file.put("fileUrl", fileUrl);
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("files", List.of(file));
        return input;
    }

    private Map<String, Object> map(Object raw) {
        Map<String, Object> result = new LinkedHashMap<>();
        ((Map<?, ?>) raw).forEach((key, value) -> result.put(String.valueOf(key), value));
        return result;
    }
}
