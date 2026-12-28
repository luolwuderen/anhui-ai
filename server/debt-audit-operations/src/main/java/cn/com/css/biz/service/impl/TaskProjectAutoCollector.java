package cn.com.css.biz.service.impl;

import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.service.RegionService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 新项目入库事件的任务清单动态归集器。
 *
 * <p>任务表单的“按条件归集”范围保存在 {@code configJson.scope}；存量“导入清单”任务若保存过
 * 结构化范围，也按同一范围归集。没有任何范围条件的纯清单任务保持创建时的固定项目集合。
 * 自定义 SQL 条件在当前版本只留存、未安全执行，启用非空 SQL 时不做动态追加，避免越过 SQL 范围。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TaskProjectAutoCollector {

    private final BizProjectMapper projectMapper;
    private final BizTaskProjectMapper taskProjectMapper;
    private final BizTaskMapper taskMapper;
    private final RegionService regionService;
    private final ObjectMapper objectMapper;

    /**
     * 返回本次事件中归属于该任务的项目 ID；对有结构化范围的任务，会把新项目幂等追加到清单。
     */
    public List<Long> collectForProjectEvent(BizTask task, List<Long> eventProjectIds) {
        return collectDetailed(task, eventProjectIds).matchedIds();
    }

    /**
     * 返回匹配项目和本次实际新加入任务清单的项目，供事件触发记录增量执行范围。
     */
    public CollectResult collectDetailed(BizTask task, List<Long> eventProjectIds) {
        if (task == null || task.getId() == null || eventProjectIds == null || eventProjectIds.isEmpty()) {
            return CollectResult.EMPTY;
        }
        List<Long> candidateIds = distinct(eventProjectIds);
        if (candidateIds.isEmpty()) {
            return CollectResult.EMPTY;
        }

        TaskScope scope = TaskScope.parse(task.getConfigJson(), objectMapper);
        if (scope.customSqlActive()) {
            log.info("任务 {} 启用了尚未支持自动归集执行的自定义 SQL，跳过新项目动态追加，仅匹配已在清单中的项目",
                    task.getId());
            return new CollectResult(intersectBound(task.getId(), candidateIds), List.of());
        }
        if (!scope.hasStructuredCriteria()) {
            // 无范围条件表示纯手工清单；新项目不能仅凭 PROJECT_NEW 事件进入任务。
            return new CollectResult(intersectBound(task.getId(), candidateIds), List.of());
        }

        List<BizProject> projects;
        try {
            projects = projectMapper.selectBatchIds(candidateIds);
        } catch (RuntimeException e) {
            log.warn("任务 {} 动态归集读取新项目失败：{}", task.getId(), e.toString());
            return CollectResult.EMPTY;
        }
        if (projects == null || projects.isEmpty()) {
            return CollectResult.EMPTY;
        }

        List<Long> matchedIds = projects.stream()
                .filter(Objects::nonNull)
                .filter(project -> matches(scope, project))
                .map(BizProject::getId)
                .toList();
        if (matchedIds.isEmpty()) {
            return CollectResult.EMPTY;
        }

        Set<Long> existingIds = new LinkedHashSet<>(safeProjectIds(task.getId()));
        List<Long> newIds = matchedIds.stream()
                .filter(id -> !existingIds.contains(id))
                .toList();
        if (!newIds.isEmpty()) {
            taskProjectMapper.insertIgnoreBatch(task.getId(), newIds);
            List<Long> boundIds = safeProjectIds(task.getId());
            int count = boundIds.size();
            if (!Objects.equals(task.getProjectCount(), count)) {
                BizTask update = new BizTask();
                update.setId(task.getId());
                update.setProjectCount(count);
                update.setUpdateTime(LocalDateTime.now());
                taskMapper.updateById(update);
            }
            log.info("任务 {} 按范围动态归集新项目 {} 个：{}", task.getId(), newIds.size(), newIds);
        }
        return new CollectResult(matchedIds, newIds);
    }

    /**
     * @param matchedIds 本次事件中命中任务范围或已在清单内的项目
     * @param addedIds   本次实际新加入任务清单的项目；不会包含此前已绑定的项目
     */
    public record CollectResult(List<Long> matchedIds, List<Long> addedIds) {
        private static final CollectResult EMPTY = new CollectResult(List.of(), List.of());

        public CollectResult {
            matchedIds = matchedIds == null ? List.of() : List.copyOf(matchedIds);
            addedIds = addedIds == null ? List.of() : List.copyOf(addedIds);
        }
    }

    private boolean matches(TaskScope scope, BizProject project) {
        if (project.getStatus() != null && project.getStatus() != 1) {
            return false;
        }
        if (!matchesRegion(scope, project)) {
            return false;
        }
        if (StringUtils.hasText(scope.batch) && !scope.batch.equals(trim(project.getBatch()))) {
            return false;
        }
        if (StringUtils.hasText(scope.unit) && !scope.unit.equals(trim(project.getUnit()))) {
            return false;
        }
        if (StringUtils.hasText(scope.projectType)
                && !scope.projectType.equals(trim(project.getProjectType()))) {
            return false;
        }
        return !StringUtils.hasText(scope.fundField)
                || scope.fundField.equals(trim(project.getFundField()));
    }

    private boolean matchesRegion(TaskScope scope, BizProject project) {
        if (!scope.hasRegionCriteria()) {
            return true;
        }
        String regionCode = trim(scope.regionCode);
        String regionName = trim(scope.region);
        String resolvedCode = regionCode;
        if (!StringUtils.hasText(resolvedCode) && StringUtils.hasText(regionName)) {
            resolvedCode = resolveRegionCode(regionName, project.getProjectCode());
        }

        String projectCode = trim(project.getRegionCode());
        String projectName = trim(project.getRegion());
        if (StringUtils.hasText(resolvedCode)) {
            try {
                List<String> codes = regionService.scopeCodes(resolvedCode);
                if (codes != null && projectCode != null && codes.contains(projectCode)) {
                    return true;
                }
                List<String> names = regionService.scopeNames(resolvedCode);
                if (names != null && projectName != null && names.contains(projectName)) {
                    return true;
                }
            } catch (RuntimeException e) {
                log.debug("区划范围展开失败，回退精确名称匹配：{}", e.toString());
            }
        }
        return regionName != null && regionName.equals(projectName);
    }

    private String resolveRegionCode(String regionText, String projectCode) {
        try {
            return regionService.resolveCode(regionText, projectCode);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private List<Long> intersectBound(Long taskId, List<Long> candidateIds) {
        Set<Long> bound = new LinkedHashSet<>(safeProjectIds(taskId));
        return candidateIds.stream().distinct().filter(bound::contains).toList();
    }

    private List<Long> safeProjectIds(Long taskId) {
        try {
            List<Long> ids = taskProjectMapper.selectProjectIds(taskId);
            return ids == null ? List.of() : ids;
        } catch (RuntimeException e) {
            log.warn("读取任务 {} 项目清单失败：{}", taskId, e.toString());
            return List.of();
        }
    }

    private List<Long> distinct(List<Long> ids) {
        Set<Long> set = new LinkedHashSet<>();
        for (Long id : ids) {
            if (id != null) {
                set.add(id);
            }
        }
        return new ArrayList<>(set);
    }

    private String trim(String value) {
        return value == null ? null : value.trim();
    }

    private record TaskScope(String region, String regionCode, String batch, String unit,
                             String projectType, String fundField, boolean sqlOn, String sql) {

        private static TaskScope parse(String configJson, ObjectMapper objectMapper) {
            if (!StringUtils.hasText(configJson)) {
                return empty();
            }
            try {
                JsonNode config = objectMapper.readTree(configJson);
                JsonNode scope = config.path("scope");
                if (scope.isMissingNode() || scope.isNull()) {
                    return empty();
                }
                return new TaskScope(
                        text(scope, "region"),
                        text(scope, "regionCode"),
                        text(scope, "batch"),
                        text(scope, "unit"),
                        text(scope, "projectType"),
                        text(scope, "fundField"),
                        scope.path("sqlOn").asBoolean(false),
                        text(scope, "sql"));
            } catch (Exception e) {
                return empty();
            }
        }

        private static TaskScope empty() {
            return new TaskScope(null, null, null, null, null, null, false, null);
        }

        private static String text(JsonNode node, String field) {
            JsonNode value = node.path(field);
            if (value.isMissingNode() || value.isNull()) {
                return null;
            }
            String text = value.asText();
            return StringUtils.hasText(text) ? text.trim() : null;
        }

        private boolean hasRegionCriteria() {
            return StringUtils.hasText(regionCode) || StringUtils.hasText(region);
        }

        private boolean hasStructuredCriteria() {
            return hasRegionCriteria()
                    || StringUtils.hasText(batch)
                    || StringUtils.hasText(unit)
                    || StringUtils.hasText(projectType)
                    || StringUtils.hasText(fundField);
        }

        private boolean customSqlActive() {
            return sqlOn && StringUtils.hasText(sql);
        }
    }
}
