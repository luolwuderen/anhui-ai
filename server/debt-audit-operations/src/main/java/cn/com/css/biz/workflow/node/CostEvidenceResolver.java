package cn.com.css.biz.workflow.node;

import cn.com.css.biz.entity.BizParseTask;
import cn.com.css.biz.mapper.BizParseTaskMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 成本测算合理性证据：从财评报告/实施方案真实解析文本中识别测算依据与成本科目。
 * 仅有本地兜底解析或无文本时不下发 COST_READY，避免把关键字缺失误判成确定不通过。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CostEvidenceResolver {

    private static final String SUFFIX = "@CPB";

    private final BizParseTaskMapper parseTaskMapper;
    private final ObjectMapper objectMapper;

    public Map<String, Object> resolve(Long projectId) {
        if (projectId == null) {
            return Map.of();
        }
        String text = latestCostText(projectId);
        if (text == null || text.isBlank()) {
            return Map.of();
        }

        boolean basisOk = containsAny(text,
                "测算依据", "计算依据", "定价依据", "收费标准", "定额", "市场价格", "合同", "历史成本", "财务评价参数");
        List<String> foundItems = new ArrayList<>();
        List<String> groups = List.of("维护费", "维修费", "养护成本", "人工", "工资", "税费", "税金",
                "折旧", "摊销", "运营费", "管理费", "财务费用", "利息");
        for (String keyword : groups) {
            if (text.contains(keyword)) {
                foundItems.add(keyword);
            }
        }
        boolean itemOk = foundItems.size() >= 2;
        boolean ok = basisOk && itemOk;

        String detail = "成本依据关键字" + (basisOk ? "已识别" : "未识别")
                + "；成本科目命中：" + (foundItems.isEmpty() ? "无" : String.join("、", foundItems));
        return Map.of(
                "COST_READY" + SUFFIX, 1,
                "COST_BASIS_OK" + SUFFIX, basisOk ? 1 : 0,
                "COST_ITEMS_OK" + SUFFIX, itemOk ? 1 : 0,
                "COST_OK" + SUFFIX, ok ? 1 : 0,
                "COST_DETAIL" + SUFFIX, detail
        );
    }

    private String latestCostText(Long projectId) {
        try {
            List<BizParseTask> tasks = parseTaskMapper.selectList(new LambdaQueryWrapper<BizParseTask>()
                    .eq(BizParseTask::getProjectId, projectId)
                    .eq(BizParseTask::getStatus, BizParseTask.STATUS_SUCCESS)
                    .eq(BizParseTask::getParseMethod, BizParseTask.METHOD_REAL)
                    .isNotNull(BizParseTask::getResultJson)
                    .orderByDesc(BizParseTask::getId));
            String fallback = null;
            for (BizParseTask task : tasks) {
                String name = task.getFileName() == null ? "" : task.getFileName();
                String type = task.getDocType() == null ? "" : task.getDocType();
                String text = readText(task);
                if (text == null) {
                    continue;
                }
                if (name.contains("财评") || name.contains("财务评估") || name.contains("财务评价")
                        || "FINANCE_REPORT".equalsIgnoreCase(type)) {
                    return text;
                }
                if (fallback == null && (name.contains("实施方案") || "IMPLEMENT_PLAN".equalsIgnoreCase(type))) {
                    fallback = text;
                }
            }
            return fallback;
        } catch (Exception e) {
            log.warn("读取成本测算文本失败 projectId={}: {}", projectId, e.toString());
            return null;
        }
    }

    private String readText(BizParseTask task) {
        try {
            JsonNode root = objectMapper.readTree(task.getResultJson());
            String text = root.path("text").asText("");
            return text.isBlank() ? null : text;
        } catch (Exception e) {
            return null;
        }
    }

    private boolean containsAny(String text, String... keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }
}
