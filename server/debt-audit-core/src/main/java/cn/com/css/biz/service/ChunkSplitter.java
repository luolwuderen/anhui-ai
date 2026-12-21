package cn.com.css.biz.service;

import cn.com.css.biz.dto.SliceStrategy;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * 切片算法（T11-04）：按章节标题与表格块切分，并支持片段重叠。
 * <p>
 * 规则：
 * <ol>
 *   <li>标题识别（可由参数关闭）：第X章/节/条/部分、一、、（一）、1. / 1.1 等短标题行，命中即开启新章节；</li>
 *   <li>表格块：连续 ≥2 行且带管道符 / 制表符 / 多空格分列，整块作为 TABLE 片段不跨片段切断，
 *       超过表格上限时按行拆分并重复首行表头；</li>
 *   <li>正文片段：章节内按段落累积到目标长度落片段，新片段前置上一片段尾部重叠字符；</li>
 *   <li>不编造页码（正文未携带页码，pageNo 为空）。</li>
 * </ol>
 */
@Component
public class ChunkSplitter {

    public static final String TYPE_TEXT = "TEXT";
    public static final String TYPE_TABLE = "TABLE";

    /** 标题行长度上限，避免把正文首句误判为标题 */
    private static final int HEADING_MAX_CHARS = 60;

    private static final Pattern HEADING = Pattern.compile(
            "^(第[一二三四五六七八九十百千零〇0-9]{1,6}[章节条部分篇]"
                    + "|[一二三四五六七八九十]{1,3}[、.．]"
                    + "|[（(][一二三四五六七八九十]{1,3}[）)]"
                    + "|[0-9]{1,2}(\\.[0-9]{1,2})*[、.．\\s])");

    /** 单个知识库片段：pageNo 为空表示正文未携带页码 */
    public record ChunkSlice(Integer pageNo, String section, String content, String type) {
    }

    private record Block(String kind, String section, String text) {
    }

    public List<ChunkSlice> split(String text, SliceStrategy strategy) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        List<Block> blocks = new ArrayList<>();
        String section = null;
        int i = 0;
        while (i < lines.length) {
            int tableEnd = tableBlockEnd(lines, i);
            if (tableEnd - i >= 2) {
                StringBuilder table = new StringBuilder();
                for (int row = i; row < tableEnd; row++) {
                    if (table.length() > 0) {
                        table.append('\n');
                    }
                    table.append(lines[row].trim());
                }
                blocks.add(new Block(TYPE_TABLE, section, table.toString()));
                i = tableEnd;
                continue;
            }
            String line = lines[i].trim();
            i++;
            if (line.isEmpty()) {
                continue;
            }
            if (strategy.headingDetect() && isHeading(line)) {
                section = truncate(line, strategy.sectionMax());
            }
            blocks.add(new Block(TYPE_TEXT, section, line));
        }
        return merge(blocks, strategy);
    }

    private List<ChunkSlice> merge(List<Block> blocks, SliceStrategy strategy) {
        Merger merger = new Merger(strategy);
        for (Block block : blocks) {
            if (TYPE_TABLE.equals(block.kind())) {
                merger.addTable(block.text(), block.section());
            } else {
                merger.addText(block.text(), block.section());
            }
        }
        return merger.finish();
    }

    /** 表格块起点向后连续表格行数 */
    private static int tableBlockEnd(String[] lines, int start) {
        int end = start;
        while (end < lines.length && isTableRow(lines[end])) {
            end++;
        }
        return end;
    }

    private static boolean isTableRow(String line) {
        String value = line == null ? "" : line.trim();
        if (value.isEmpty()) {
            return false;
        }
        if (value.indexOf('|') >= 0 && countChar(value, '|') >= 2) {
            return true;
        }
        if (value.indexOf('\t') >= 0) {
            return true;
        }
        return value.matches(".*\\S {2,}\\S.*\\S {2,}\\S.*");
    }

    private static int countChar(String value, char target) {
        int count = 0;
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) == target) {
                count++;
            }
        }
        return count;
    }

    private static boolean isHeading(String line) {
        if (line.length() > HEADING_MAX_CHARS) {
            return false;
        }
        if (line.endsWith("。") || line.endsWith("；") || line.endsWith("，")) {
            return false;
        }
        return HEADING.matcher(line).find();
    }

    /** 在容量窗口尾部尽量按标点断句，找不到则硬切 */
    private static int breakPoint(String text, int capacity) {
        if (capacity >= text.length()) {
            return text.length();
        }
        if (capacity <= 0) {
            return 0;
        }
        int from = Math.max(1, capacity - Math.min(80, Math.max(10, capacity / 5)));
        for (int i = capacity; i >= from; i--) {
            char c = text.charAt(i - 1);
            if (c == '。' || c == '！' || c == '？' || c == '；' || c == '，' || c == '、' || c == '\n') {
                return i;
            }
        }
        return capacity;
    }

    /** 片段尾部重叠：优先从标点/换行/空格后开始，内容不超过重叠长度时不重叠 */
    static String overlapTail(String content, int overlap) {
        if (overlap <= 0 || content == null || content.length() <= overlap) {
            return null;
        }
        String tail = content.substring(content.length() - overlap);
        for (int i = 0; i < tail.length(); i++) {
            char c = tail.charAt(i);
            if (c == '，' || c == '。' || c == '；' || c == '、' || c == '\n' || c == '：' || c == ' ') {
                String rest = tail.substring(i + 1).trim();
                if (!rest.isEmpty()) {
                    return rest;
                }
                break;
            }
        }
        String trimmed = tail.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String label(String section, String content, int maxChars) {
        String raw = section;
        if (raw == null || raw.isBlank()) {
            int index = content.indexOf('\n');
            raw = (index < 0 ? content : content.substring(0, index)).trim();
        }
        return truncate(raw, maxChars);
    }

    private static String truncate(String value, int maxChars) {
        String text = value == null ? "" : value.trim();
        return text.length() > maxChars ? text.substring(0, maxChars) : text;
    }

    /** 合并状态：缓冲正文、处理章节切换、重叠与表格拆分 */
    private static final class Merger {

        private final List<ChunkSlice> out = new ArrayList<>();
        private final SliceStrategy strategy;
        private final StringBuilder buffer = new StringBuilder();
        private String bufferSection;
        private String overlapTail;
        private String overlapSection;

        Merger(SliceStrategy strategy) {
            this.strategy = strategy;
        }

        void addText(String text, String section) {
            if (buffer.length() > 0 && section != null && !Objects.equals(bufferSection, section)) {
                flush();
            }
            String remaining = text;
            while (!remaining.isEmpty()) {
                if (buffer.length() == 0) {
                    bufferSection = section;
                    if (overlapTail != null && Objects.equals(overlapSection, bufferSection)) {
                        buffer.append(overlapTail);
                    }
                }
                int separator = buffer.length() > 0 ? 1 : 0;
                int capacity = strategy.chunkSize() - buffer.length() - separator;
                if (capacity <= 0) {
                    flush();
                    continue;
                }
                if (remaining.length() <= capacity) {
                    if (separator > 0) {
                        buffer.append('\n');
                    }
                    buffer.append(remaining);
                    remaining = "";
                } else {
                    int take = breakPoint(remaining, capacity);
                    if (take <= 0) {
                        flush();
                        continue;
                    }
                    if (separator > 0) {
                        buffer.append('\n');
                    }
                    buffer.append(remaining, 0, take);
                    remaining = remaining.substring(take);
                    flush();
                }
            }
        }

        void addTable(String tableText, String section) {
            flush();
            int max = strategy.tableMax();
            String[] rows = tableText.split("\n");
            String header = rows.length > 0 ? rows[0] : "";
            StringBuilder part = new StringBuilder();
            for (String row : rows) {
                if (part.length() > 0 && part.length() + row.length() + 1 > max) {
                    emit(part, section, TYPE_TABLE);
                    if (!header.isEmpty() && !header.equals(row)) {
                        part.append(header);
                    }
                }
                if (part.length() > 0) {
                    part.append('\n');
                }
                part.append(row);
            }
            emit(part, section, TYPE_TABLE);
        }

        List<ChunkSlice> finish() {
            flush();
            return out;
        }

        private void flush() {
            if (buffer.length() == 0) {
                return;
            }
            emit(buffer, bufferSection, TYPE_TEXT);
        }

        private void emit(StringBuilder content, String section, String type) {
            if (content.length() == 0) {
                return;
            }
            String text = content.toString();
            out.add(new ChunkSlice(null, label(section, text, strategy.sectionMax()), text, type));
            if (TYPE_TEXT.equals(type)) {
                overlapTail = overlapTail(text, strategy.overlap());
                overlapSection = section;
            } else {
                overlapTail = null;
                overlapSection = null;
            }
            content.setLength(0);
        }
    }
}
