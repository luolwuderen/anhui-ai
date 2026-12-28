package cn.com.css.biz.workflow.node;

import cn.com.css.biz.entity.BizKbChunk;
import cn.com.css.biz.entity.BizKbDoc;
import cn.com.css.biz.entity.BizKbLib;
import cn.com.css.biz.entity.BizProjectDeclare;
import cn.com.css.biz.mapper.BizKbChunkMapper;
import cn.com.css.biz.mapper.BizKbDocMapper;
import cn.com.css.biz.mapper.BizKbLibMapper;
import cn.com.css.biz.mapper.BizProjectDeclareMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 本批次债券发行金额证据解析器。
 *
 * <p>续发批次的实施方案、财评报告和法律意见书可能仍记载项目债券总额或原批次/年度发行计划，
 * 不能直接与本次系统申请（发行）金额比较。本解析器优先读取申报扩展表中的“本批次发行金额”，
 * 缺失时从项目知识库的《发行情况补充说明》（部分项目文件名不规范，按“本次发行”段落识别）
 * 提取本次发行金额，供 R-2026-065 使用独立的 {@code SUP} 文档后缀。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CurrentIssueEvidenceResolver {

    public static final String DOC_SUP = "SUP";
    public static final String AMOUNT_VAR = "BATCH_ISSUE_AMOUNT";
    public static final String SOURCE_VAR = "BATCH_ISSUE_SOURCE";

    private static final Pattern AMOUNT_PATTERN = Pattern.compile("([0-9][0-9,]*(?:\\.\\d+)?)\\s*(亿元|万元|元)?");
    private static final Pattern CURRENT_ISSUE_PATTERN = Pattern.compile(
            "(?:本次|本批次|本期)[^。；;\\n]{0,80}?"
                    + "(?:发行|融资|申请)[^。；;\\n]{0,60}?"
                    + "([0-9][0-9,]*(?:\\.\\d+)?)\\s*(亿元|万元|元)?");

    private final BizProjectDeclareMapper declareMapper;
    private final BizKbLibMapper kbLibMapper;
    private final BizKbDocMapper kbDocMapper;
    private final BizKbChunkMapper kbChunkMapper;

    public Map<String, Object> resolve(Long projectId) {
        Map<String, Object> variables = new LinkedHashMap<>();
        if (projectId == null) {
            return variables;
        }
        Evidence evidence = fromDeclare(projectId);
        if (evidence == null) {
            evidence = fromKnowledgeBase(projectId);
        }
        if (evidence == null) {
            return variables;
        }
        variables.put(AMOUNT_VAR, evidence.amountText());
        variables.put(AMOUNT_VAR + "@" + DOC_SUP, evidence.amountText());
        if (StringUtils.hasText(evidence.source())) {
            variables.put(SOURCE_VAR, evidence.source());
            variables.put(SOURCE_VAR + "@" + DOC_SUP, evidence.source());
        }
        return variables;
    }

    private Evidence fromDeclare(Long projectId) {
        List<BizProjectDeclare> rows;
        try {
            rows = declareMapper.selectList(new LambdaQueryWrapper<BizProjectDeclare>()
                    .eq(BizProjectDeclare::getProjectId, projectId));
        } catch (RuntimeException e) {
            log.debug("读取申报扩展金额失败：projectId={}, reason={}", projectId, e.toString());
            return null;
        }
        if (rows == null || rows.isEmpty()) {
            return null;
        }

        Evidence fallback = null;
        for (BizProjectDeclare row : rows) {
            String label = row.getItemLabel();
            if (!StringUtils.hasText(label) || !containsAny(label, "金额", "融资")) {
                continue;
            }
            Amount amount = parseAmount(row.getItemValue());
            if (amount == null) {
                continue;
            }
            Evidence evidence = new Evidence(amount.normalizedText(), "申报项：" + label.trim());
            if (containsAny(label, "本批次", "本期")) {
                return evidence;
            }
            if (fallback == null && containsAny(label, "本次", "发行", "申请")) {
                fallback = evidence;
            }
        }
        return fallback;
    }

    private Evidence fromKnowledgeBase(Long projectId) {
        List<BizKbLib> libs;
        try {
            libs = kbLibMapper.selectList(new LambdaQueryWrapper<BizKbLib>()
                    .eq(BizKbLib::getScope, "PROJECT")
                    .eq(BizKbLib::getProjectId, projectId));
        } catch (RuntimeException e) {
            log.debug("读取项目知识库失败：projectId={}, reason={}", projectId, e.toString());
            return null;
        }
        if (libs == null || libs.isEmpty()) {
            return null;
        }
        List<Long> libIds = libs.stream().map(BizKbLib::getId).toList();

        List<BizKbDoc> docs;
        try {
            docs = kbDocMapper.selectList(new LambdaQueryWrapper<BizKbDoc>()
                    .in(BizKbDoc::getLibId, libIds));
        } catch (RuntimeException e) {
            log.debug("读取知识库文档失败：projectId={}, reason={}", projectId, e.toString());
            return null;
        }
        if (docs == null || docs.isEmpty()) {
            return null;
        }
        Map<Long, BizKbDoc> docMap = new LinkedHashMap<>();
        docs.forEach(doc -> docMap.put(doc.getId(), doc));

        List<BizKbChunk> chunks;
        try {
            chunks = kbChunkMapper.selectList(new LambdaQueryWrapper<BizKbChunk>()
                    .in(BizKbChunk::getDocId, docMap.keySet())
                    .and(wrapper -> wrapper.like(BizKbChunk::getContent, "本次")
                            .or().like(BizKbChunk::getContent, "本批次"))
                    .orderByAsc(BizKbChunk::getDocId)
                    .orderByAsc(BizKbChunk::getChunkNo));
        } catch (RuntimeException e) {
            log.debug("读取发行说明分块失败：projectId={}, reason={}", projectId, e.toString());
            return null;
        }
        if (chunks == null || chunks.isEmpty()) {
            return null;
        }

        Evidence best = null;
        int bestScore = Integer.MIN_VALUE;
        for (BizKbChunk chunk : chunks) {
            BizKbDoc doc = docMap.get(chunk.getDocId());
            String docName = doc == null ? null : doc.getDocName();
            String normalized = normalizeWhitespace(chunk.getContent());
            Matcher matcher = CURRENT_ISSUE_PATTERN.matcher(normalized);
            while (matcher.find()) {
                Amount amount = amountFromMatch(normalized, matcher);
                if (amount == null || amount.value().signum() <= 0) {
                    continue;
                }
                String window = normalized.substring(Math.max(0, matcher.start() - 20),
                        Math.min(normalized.length(), matcher.end() + 20));
                int score = score(docName, normalized, window);
                if (score > bestScore) {
                    bestScore = score;
                    String sourceDoc = StringUtils.hasText(docName)
                            ? docName.replaceFirst("\\.(?i:txt|pdf|doc|docx|ofd)$", "")
                            : "项目知识库";
                    String page = chunk.getPageNo() != null ? "第" + chunk.getPageNo() + "页" : "";
                    best = new Evidence(amount.normalizedText(),
                            "《" + sourceDoc + "》" + page + "：" + compact(window));
                }
            }
        }
        return best;
    }

    private int score(String docName, String content, String window) {
        int score = 0;
        String name = docName == null ? "" : docName;
        if (name.contains("补充说明") || name.contains("发行情况")) {
            score += 100;
        }
        if (content.contains("已完成") && content.contains("总投资")) {
            score += 40;
        }
        if (window.contains("发行金额为") || window.contains("发行金额及")) {
            score += 20;
        }
        if (window.contains("拟发行") || window.contains("计划发行金额为")) {
            score -= 30;
        }
        // 发行情况表常把“发行金额（万元）”作为表头，单位在数字之前。
        if (window.contains("（万元）") || window.contains("(万元)")) {
            score += 10;
        }
        return score;
    }

    private Amount amountFromMatch(String text, Matcher matcher) {
        String number = matcher.group(1);
        String unit = matcher.group(2);
        if (!StringUtils.hasText(unit)) {
            String prefix = text.substring(Math.max(0, matcher.start() - 30), matcher.start(1));
            Matcher unitMatcher = Pattern.compile("(亿元|万元|元)\\s*[）)]?\\s*$").matcher(prefix);
            if (unitMatcher.find()) {
                unit = unitMatcher.group(1);
            } else {
                unit = "万元";
            }
        }
        try {
            return new Amount(new BigDecimal(number.replace(",", "").replace("，", "")), unit);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Amount parseAmount(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String normalized = normalizeWhitespace(raw);
        Matcher matcher = AMOUNT_PATTERN.matcher(normalized);
        if (!matcher.find()) {
            return null;
        }
        try {
            BigDecimal value = new BigDecimal(matcher.group(1).replace(",", "").replace("，", ""));
            String unit = matcher.group(2);
            if (!StringUtils.hasText(unit)) {
                unit = normalized.contains("亿元") ? "亿元"
                        : normalized.contains("元") && !normalized.contains("万元") ? "元" : "万元";
            }
            return new Amount(value, unit);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean containsAny(String text, String... keys) {
        for (String key : keys) {
            if (text.contains(key)) {
                return true;
            }
        }
        return false;
    }

    private String normalizeWhitespace(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").trim();
    }

    private String compact(String text) {
        String value = normalizeWhitespace(text);
        return value.length() > 120 ? value.substring(0, 120) : value;
    }

    private record Amount(BigDecimal value, String unit) {
        private BigDecimal normalizedWan() {
            return switch (unit) {
                case "亿元" -> value.multiply(BigDecimal.valueOf(10_000));
                case "元" -> value.divide(BigDecimal.valueOf(10_000), 6, RoundingMode.HALF_UP);
                default -> value;
            };
        }

        private String normalizedText() {
            BigDecimal amount = normalizedWan().stripTrailingZeros();
            return amount.toPlainString() + "万元";
        }
    }

    private record Evidence(String amountText, String source) {
    }
}
