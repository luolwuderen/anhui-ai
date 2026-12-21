package cn.com.css.biz.workflow.node;

import cn.com.css.biz.entity.BizParseTask;
import cn.com.css.biz.entity.BizProjectFile;
import cn.com.css.biz.mapper.BizParseTaskMapper;
import cn.com.css.biz.mapper.BizProjectFileMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 材料合规变量解析器：以项目材料登记和真实解析任务为证据来源，按文档类别汇总
 * 文件名、格式、首页关键字、首页/全文印章、正文和重复提交情况。
 *
 * <p>本地兜底解析（无 result_json）不能提供真实首页文字和印章证据，相关变量不下发，
 * 规则引擎据此输出“依据不足”，不把模拟统计当成真实 OCR/印章结果。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class MaterialEvidenceResolver {

    public static final String DOC_SFA = "SFA";
    public static final String DOC_CPB = "CPB";
    public static final String DOC_LGL = "LGL";
    public static final String DOC_APR = "APR";

    private static final List<String> ALLOWED_EXTENSIONS = List.of("pdf", "doc", "docx", "ofd");

    private final BizParseTaskMapper parseTaskMapper;
    private final BizProjectFileMapper projectFileMapper;
    private final ObjectMapper objectMapper;

    private record DocDef(String code, String label, List<String> docTypes, List<String> nameKeywords,
                          boolean sealFirstPage) {
    }

    private record Candidate(String fileName, BizParseTask latestTask, BizParseTask evidenceTask) {
    }

    private record FileEvidence(String fileName, boolean formatOk, boolean nameOk,
                                 Boolean firstKeywordOk, Boolean sealOk, Integer firstSealCount,
                                 Integer allSealCount, Integer textLength, String contentHash,
                                 String detail) {
    }

    public Map<String, Object> resolve(Long projectId) {
        Map<String, Object> variables = new LinkedHashMap<>();
        if (projectId == null) {
            return variables;
        }

        List<BizParseTask> tasks;
        try {
            tasks = parseTaskMapper.selectList(new LambdaQueryWrapper<BizParseTask>()
                    .eq(BizParseTask::getProjectId, projectId)
                    .eq(BizParseTask::getStatus, BizParseTask.STATUS_SUCCESS)
                    .orderByDesc(BizParseTask::getId));
        } catch (RuntimeException e) {
            log.warn("材料合规变量读取解析任务失败：projectId={}, reason={}", projectId, e.toString());
            tasks = List.of();
        }

        List<BizProjectFile> files;
        try {
            files = projectFileMapper.selectList(new LambdaQueryWrapper<BizProjectFile>()
                    .eq(BizProjectFile::getProjectId, projectId)
                    .orderByAsc(BizProjectFile::getSort)
                    .orderByAsc(BizProjectFile::getId));
        } catch (RuntimeException e) {
            log.warn("材料合规变量读取材料登记失败：projectId={}, reason={}", projectId, e.toString());
            files = List.of();
        }

        for (DocDef doc : definitions()) {
            List<Candidate> candidates = selectCandidates(doc, files, tasks);
            if (candidates.isEmpty()) {
                continue;
            }
            List<FileEvidence> evidences = new ArrayList<>();
            for (Candidate candidate : candidates) {
                evidences.add(evaluate(doc, candidate));
            }
            putAggregate(variables, doc, candidates, evidences);
        }
        return variables;
    }

    private List<DocDef> definitions() {
        return List.of(
                new DocDef(DOC_SFA, "实施方案", List.of("IMPLEMENT_PLAN"), List.of("实施方案"), true),
                new DocDef(DOC_CPB, "财评报告", List.of("FINANCE_REPORT"),
                        List.of("财务评估", "财务评价"), true),
                new DocDef(DOC_LGL, "法律意见书", List.of("LEGAL_OPINION"), List.of("法律意见书"), true),
                new DocDef(DOC_APR, "批复材料", List.of(), List.of("批复"), false)
        );
    }

    private List<Candidate> selectCandidates(DocDef doc, List<BizProjectFile> files,
                                            List<BizParseTask> tasks) {
        Map<String, String> fileNames = new LinkedHashMap<>();
        for (BizProjectFile file : files) {
            if (!Integer.valueOf(1).equals(file.getUploadedFlag()) || !hasText(file.getFileName())) {
                continue;
            }
            String normalized = normalizeName(file.getFileName());
            if (matches(doc, file.getFileName(), null)) {
                fileNames.putIfAbsent(normalized, file.getFileName().trim());
            }
        }

        Map<String, List<BizParseTask>> tasksByName = new LinkedHashMap<>();
        for (BizParseTask task : tasks) {
            if (!hasText(task.getFileName()) || !matches(doc, task.getFileName(), task.getDocType())) {
                continue;
            }
            String normalized = normalizeName(task.getFileName());
            fileNames.putIfAbsent(normalized, task.getFileName().trim());
            tasksByName.computeIfAbsent(normalized, key -> new ArrayList<>()).add(task);
        }

        List<Candidate> candidates = new ArrayList<>();
        for (Map.Entry<String, String> entry : fileNames.entrySet()) {
            List<BizParseTask> sameFileTasks = tasksByName.getOrDefault(entry.getKey(), List.of());
            BizParseTask latest = sameFileTasks.isEmpty() ? null : sameFileTasks.get(0);
            BizParseTask evidence = null;
            for (BizParseTask task : sameFileTasks) {
                if (BizParseTask.METHOD_REAL.equals(task.getParseMethod()) && hasText(task.getResultJson())) {
                    evidence = task;
                    break;
                }
            }
            candidates.add(new Candidate(entry.getValue(), latest, evidence));
        }
        return candidates;
    }

    private boolean matches(DocDef doc, String fileName, String docType) {
        String compact = compactText(fileName);
        boolean nameMatch = doc.nameKeywords().stream().anyMatch(compact::contains);
        if (DOC_APR.equals(doc.code())) {
            return nameMatch;
        }
        boolean typeMatch = doc.docTypes().stream().anyMatch(type -> type.equalsIgnoreCase(docType));
        return typeMatch || nameMatch;
    }

    private FileEvidence evaluate(DocDef doc, Candidate candidate) {
        String fileName = candidate.fileName();
        String ext = extension(fileName);
        boolean formatOk = ALLOWED_EXTENSIONS.contains(ext);
        String compactName = compactText(fileName);
        boolean nameOk = doc.nameKeywords().stream().anyMatch(compactName::contains);

        BizParseTask task = candidate.evidenceTask();
        if (task == null) {
            String detail = fileName + "：" + (formatOk ? "格式符合" : "格式不支持（" + ext + "）")
                    + "；文件名关键字" + (nameOk ? "符合" : "不符合")
                    + "；缺少真实解析结果，首页文字、正文和印章无法判定";
            return new FileEvidence(fileName, formatOk, nameOk, null, null, null, null,
                    null, null, detail);
        }

        JsonNode root = parseJson(task.getResultJson());
        String fullText = root == null ? "" : root.path("text").asText("");
        int textLength = fullText == null ? 0 : fullText.trim().length();
        String firstPageText = root == null ? "" : firstPageText(root, fullText);
        String compactFirstPage = compactText(firstPageText);
        boolean firstKeywordOk = doc.nameKeywords().stream().anyMatch(compactFirstPage::contains);

        JsonNode seals = root == null ? null : root.path("seals");
        String sealStatus = root == null ? "" : root.path("sealStatus").asText("");
        int allSealCount = 0;
        int firstSealCount = 0;
        if (seals != null && seals.isArray()) {
            for (JsonNode seal : seals) {
                allSealCount++;
                int page = seal.path("page").asInt(-1);
                if (page <= 1) {
                    firstSealCount++;
                }
            }
        }
        // 旧解析结果没有 sealStatus；只有实际识别到印章时才可确认检测链路已执行。
        boolean sealKnown = "CONFIGURED".equalsIgnoreCase(sealStatus)
                || "SUCCESS".equalsIgnoreCase(sealStatus)
                || (seals != null && seals.isArray() && !seals.isEmpty());
        Boolean sealOk = sealKnown
                ? (doc.sealFirstPage() ? firstSealCount > 0 : allSealCount > 0)
                : null;

        String contentHash = textLength > 0 ? sha256(compactText(fullText)) : null;
        List<String> parts = new ArrayList<>();
        parts.add(fileName + "：" + (formatOk ? "格式符合" : "格式不支持（" + ext + "）"));
        parts.add("文件名关键字" + (nameOk ? "符合" : "不符合"));
        parts.add("首页关键字" + (firstKeywordOk ? "符合" : "未检出"));
        if (sealKnown) {
            parts.add(doc.sealFirstPage()
                    ? "首页印章 " + firstSealCount + " 枚"
                    : "全文印章 " + allSealCount + " 枚");
        } else {
            parts.add("印章识别服务未配置或未返回结果，需人工核验");
        }
        parts.add(textLength > 0 ? "正文非空" : "正文为空");
        return new FileEvidence(fileName, formatOk, nameOk, firstKeywordOk, sealOk,
                firstSealCount, allSealCount, textLength, contentHash, String.join("；", parts));
    }

    private void putAggregate(Map<String, Object> variables, DocDef doc,
                              List<Candidate> candidates, List<FileEvidence> evidences) {
        String suffix = "@" + doc.code();
        String fileNames = String.join("、", candidates.stream().map(Candidate::fileName).toList());
        StringBuilder detail = new StringBuilder(String.join("\n",
                evidences.stream().map(FileEvidence::detail).toList()));

        boolean formatOk = evidences.stream().allMatch(FileEvidence::formatOk);
        boolean nameOk = evidences.stream().allMatch(FileEvidence::nameOk);
        variables.put("MAT_PRESENT" + suffix, 1);
        variables.put("MAT_FILE_COUNT" + suffix, candidates.size());
        variables.put("MAT_FILE_NAMES" + suffix, fileNames);
        variables.put("MAT_FORMAT_OK" + suffix, formatOk ? 1 : 0);
        variables.put("MAT_NAME_OK" + suffix, nameOk ? 1 : 0);
        variables.put("MAT_LOCATION_FILE" + suffix, candidates.get(0).fileName());
        variables.put("MAT_PAGE_HINT" + suffix, doc.sealFirstPage() ? "文件第一页" : "全文");

        boolean evidenceComplete = evidences.stream()
                .allMatch(e -> e.firstKeywordOk() != null && e.textLength() != null);
        if (evidenceComplete) {
            boolean keywordOk = evidences.stream().allMatch(FileEvidence::firstKeywordOk);
            int minTextLength = evidences.stream()
                    .map(FileEvidence::textLength)
                    .min(Integer::compareTo).orElse(0);
            variables.put("MAT_FIRST_KEYWORD_OK" + suffix, keywordOk ? 1 : 0);
            variables.put("MAT_TEXT_LENGTH" + suffix, minTextLength);

            Map<String, Integer> hashCount = new LinkedHashMap<>();
            for (FileEvidence evidence : evidences) {
                if (evidence.contentHash() != null) {
                    hashCount.merge(evidence.contentHash(), 1, Integer::sum);
                }
            }
            boolean duplicated = hashCount.values().stream().anyMatch(count -> count > 1);
            variables.put("MAT_DUPLICATE_OK" + suffix, duplicated ? 0 : 1);
            if (duplicated) {
                detail.append("\n存在不同文件名但正文内容一致的重复提交材料。");
            }
        } else {
            detail.append("\n部分材料缺少真实解析正文，首页关键字、正文长度或重复提交项依据不足。");
        }

        boolean sealEvidenceComplete = evidences.stream().allMatch(e -> e.sealOk() != null);
        if (sealEvidenceComplete) {
            if (doc.sealFirstPage()) {
                int minSeals = evidences.stream()
                        .map(FileEvidence::firstSealCount)
                        .min(Integer::compareTo).orElse(0);
                variables.put("MAT_FIRST_SEAL_COUNT" + suffix, minSeals);
            } else {
                int minSeals = evidences.stream()
                        .map(FileEvidence::allSealCount)
                        .min(Integer::compareTo).orElse(0);
                variables.put("MAT_SEAL_COUNT" + suffix, minSeals);
            }
        }

        variables.put("MAT_DETAIL" + suffix, detail.length() > 1200
                ? detail.substring(0, 1200) : detail.toString());
    }

    private JsonNode parseJson(String json) {
        if (!hasText(json)) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            log.warn("解析任务 result_json 不是合法 JSON：{}", e.getMessage());
            return null;
        }
    }

    private String firstPageText(JsonNode root, String fullText) {
        JsonNode blocks = root.path("blocks");
        if (blocks.isArray()) {
            StringBuilder pageText = new StringBuilder();
            for (JsonNode block : blocks) {
                if (block.path("page").asInt(-1) <= 1) {
                    String text = block.path("text").asText("");
                    if (!text.isBlank()) {
                        pageText.append(text).append('\n');
                    }
                }
            }
            if (!pageText.isEmpty()) {
                return pageText.toString();
            }
        }
        if (fullText == null) {
            return "";
        }
        return fullText.length() > 1200 ? fullText.substring(0, 1200) : fullText;
    }

    private String extension(String fileName) {
        if (!hasText(fileName) || !fileName.contains(".")) {
            return "";
        }
        return fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }

    private String normalizeName(String fileName) {
        return compactText(fileName).toLowerCase(Locale.ROOT);
    }

    private String compactText(String text) {
        if (text == null) {
            return "";
        }
        return text.replaceAll("\\s+", "");
    }

    private String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return Integer.toHexString(text.hashCode());
        }
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
