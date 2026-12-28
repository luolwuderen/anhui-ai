package cn.com.css.biz.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.WorkflowNodeLogVO;
import cn.com.css.biz.dto.WorkflowNodeSpecVO;
import cn.com.css.biz.dto.WorkflowStepDetailVO;
import cn.com.css.biz.dto.WorkflowStepSaveRequest;
import cn.com.css.biz.dto.WorkflowStepValidationVO;
import cn.com.css.biz.dto.WorkflowStepVO;
import cn.com.css.biz.dto.WorkflowVO;
import cn.com.css.biz.dto.WorkflowVersionVO;
import cn.com.css.biz.entity.BizWorkflow;
import cn.com.css.biz.entity.BizWorkflowNodeLog;
import cn.com.css.biz.entity.BizWorkflowRun;
import cn.com.css.biz.entity.BizWorkflowStep;
import cn.com.css.biz.entity.BizWorkflowVersion;
import cn.com.css.biz.mapper.BizWorkflowMapper;
import cn.com.css.biz.mapper.BizWorkflowNodeLogMapper;
import cn.com.css.biz.mapper.BizWorkflowRunMapper;
import cn.com.css.biz.mapper.BizWorkflowStepMapper;
import cn.com.css.biz.mapper.BizWorkflowVersionMapper;
import cn.com.css.biz.service.WorkflowDesignService;
import cn.com.css.biz.workflow.WorkflowStepConverter;
import cn.com.css.biz.workflow.WorkflowStepValidator;
import cn.com.css.biz.workflow.dsl.WorkflowDefinition;
import cn.com.css.biz.workflow.dsl.WorkflowDslValidator;
import cn.com.css.biz.workflow.dsl.WorkflowEdge;
import cn.com.css.biz.workflow.dsl.WorkflowIssue;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodePolicies;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.dsl.WorkflowStep;
import cn.com.css.biz.workflow.dsl.WorkflowValidation;
import cn.com.css.biz.workflow.engine.WorkflowNodeHandler;
import cn.com.css.biz.workflow.engine.WorkflowNodeRegistry;
import cn.com.css.common.exception.BizException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@link WorkflowDesignService} 的默认实现。
 *
 * <p>步骤与图形定义的关系：步骤模式（pipeline_mode=STEP）下步骤是执行依据，
 * 保存步骤时会同步生成一条线性图形定义，保证画布展示、单节点调试与子流程解析仍然可用；
 * 图形模式（DAG）沿用原有 nodes/edges 执行链路，二者互不影响。
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class WorkflowDesignServiceImpl implements WorkflowDesignService {

    /** 图形失败策略到步骤失败策略的映射：ABORT→FAIL_FAST、RETRY→RETRY，SKIP/CONTINUE→SKIP */
    private static final Map<String, String> STRATEGY_TO_POLICY = Map.of(
            "ABORT", WorkflowNodePolicies.FAIL_FAST,
            "SKIP", WorkflowNodePolicies.SKIP,
            "RETRY", WorkflowNodePolicies.RETRY,
            "CONTINUE", WorkflowNodePolicies.SKIP);

    private final BizWorkflowMapper workflowMapper;
    private final BizWorkflowStepMapper stepMapper;
    private final BizWorkflowVersionMapper versionMapper;
    private final BizWorkflowNodeLogMapper nodeLogMapper;
    private final BizWorkflowRunMapper runMapper;
    private final WorkflowNodeRegistry nodeRegistry;
    private final WorkflowStepValidator stepValidator;
    private final WorkflowDslValidator dslValidator;
    private final ObjectMapper objectMapper;

    @Override
    public List<WorkflowNodeSpecVO> nodeCatalog() {
        return nodeRegistry.specs();
    }

    @Override
    public WorkflowStepDetailVO steps(Long workflowId) {
        BizWorkflow workflow = require(workflowId);
        List<WorkflowStep> steps = readSteps(workflowId);
        return detail(workflow, steps, new ArrayList<>());
    }

    @Override
    public WorkflowStepDetailVO convert(Long workflowId) {
        BizWorkflow workflow = require(workflowId);
        WorkflowDefinition definition = readDefinition(workflow);
        List<String> warnings = new ArrayList<>();
        List<WorkflowStep> steps = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (WorkflowNode node : definition.getNodes() == null ? List.<WorkflowNode>of() : definition.getNodes()) {
            if (node == null || node.getType() == null) {
                continue;
            }
            if (WorkflowNodeTypes.CONTROL.contains(node.getType())) {
                warnings.add("已忽略控制节点「" + nodeName(node) + "」（" + node.getType() + "）：步骤编排为顺序执行，不含分支与子流程");
                continue;
            }
            if (!nodeRegistry.supports(node.getType())) {
                warnings.add("已忽略未注册节点「" + nodeName(node) + "」（" + node.getType() + "）");
                continue;
            }
            if (!seen.add(node.getType())) {
                warnings.add("节点 " + node.getType() + " 重复出现，转换后只保留首个");
                continue;
            }
            WorkflowStep step = new WorkflowStep();
            step.setNodeCode(node.getType());
            step.setNodeName(nodeName(node));
            step.setConfig(node.getConfig() == null ? new LinkedHashMap<>() : new LinkedHashMap<>(node.getConfig()));
            step.setLayoutX(node.getX());
            step.setLayoutY(node.getY());
            WorkflowNodeHandler handler = nodeRegistry.require(node.getType());
            String strategy = node.getFailStrategy() == null || node.getFailStrategy().isBlank()
                    ? definition.getFailStrategy() : node.getFailStrategy();
            step.setPolicy(strategy == null || strategy.isBlank() ? null : STRATEGY_TO_POLICY.get(strategy.toUpperCase()));
            steps.add(step);
        }
        if (steps.isEmpty()) {
            throw new BizException("当前图形编排没有可转换为步骤的业务节点，请先在画布中配置节点");
        }
        normalize(steps);
        WorkflowStepDetailVO detail = detail(workflow, steps, warnings);
        if (!detail.getValidation().isValid()) {
            warnings.add("转换结果未通过校验：" + String.join("；", detail.getValidation().getErrors()));
        }
        return detail;
    }

    @Override
    @Transactional
    public WorkflowStepDetailVO saveSteps(Long workflowId, WorkflowStepSaveRequest request) {
        BizWorkflow workflow = require(workflowId);
        if (BizWorkflow.STATUS_ENABLED.equals(workflow.getStatus())) {
            throw new BizException("流程已启用，请先停用后再编辑");
        }
        if (request == null || request.getSteps() == null || request.getSteps().isEmpty()) {
            throw new BizException("请至少配置一个执行步骤");
        }
        List<WorkflowStep> steps = new ArrayList<>();
        for (int i = 0; i < request.getSteps().size(); i++) {
            steps.add(WorkflowStepConverter.fromVO(request.getSteps().get(i), i));
        }
        normalize(steps);
        WorkflowStepValidationVO validation = stepValidator.validate(steps);
        if (!validation.isValid()) {
            throw new BizException("步骤编排校验未通过：" + String.join("；", validation.getErrors()));
        }
        replaceSteps(workflowId, steps);
        WorkflowDefinition definition = linearDefinition(workflow, steps);
        workflow.setDefinitionJson(writeJson(definition));
        workflow.setNodeCount(steps.size());
        workflow.setEdgeCount(Math.max(0, steps.size() - 1));
        workflow.setFailStrategy(defaultFailStrategy(definition));
        workflow.setPipelineMode(BizWorkflow.MODE_STEP);
        workflow.setVersion(bump(workflow.getVersion()));
        workflow.setUpdatedBy(operator());
        workflow.setUpdateTime(LocalDateTime.now());
        workflowMapper.updateById(workflow);
        return steps(workflowId);
    }

    @Override
    @Transactional
    public WorkflowVO switchMode(Long workflowId, String mode) {
        BizWorkflow workflow = require(workflowId);
        String target = mode == null ? "" : mode.trim().toUpperCase();
        if (!BizWorkflow.MODE_DAG.equals(target) && !BizWorkflow.MODE_STEP.equals(target)) {
            throw new BizException("编排模式仅支持 DAG 或 STEP");
        }
        if (BizWorkflow.MODE_STEP.equals(target)) {
            List<WorkflowStep> steps = readSteps(workflowId);
            if (steps.isEmpty()) {
                throw new BizException("请先配置并保存执行步骤，再切换为步骤编排");
            }
            WorkflowStepValidationVO validation = stepValidator.validate(steps);
            if (!validation.isValid()) {
                throw new BizException("步骤编排校验未通过：" + String.join("；", validation.getErrors()));
            }
        }
        workflow.setPipelineMode(target);
        workflow.setUpdatedBy(operator());
        workflow.setUpdateTime(LocalDateTime.now());
        workflowMapper.updateById(workflow);
        return toVO(workflow, readSteps(workflowId));
    }

    @Override
    @Transactional
    public WorkflowVO publish(Long workflowId) {
        BizWorkflow workflow = require(workflowId);
        List<WorkflowStep> steps = readSteps(workflowId);
        WorkflowDefinition definition = readDefinition(workflow);
        if (BizWorkflow.ENGINE_DIFY.equalsIgnoreCase(workflow.getEngineType())) {
            // DIFY 流程的节点定义、校验和发布均以 Dify 画布为准；本地仅维护绑定与启用状态。
            int next = Math.max(value(workflow.getVersionNo()), maxVersion(workflowId)) + 1;
            Snapshot snapshot = new Snapshot(workflow.getName(), workflow.getDescription(),
                    workflow.getFailStrategy(), mode(workflow), definition, steps);
            recordVersion(workflowId, next, writeJson(snapshot), operator(), "发布 Dify 绑定流程");
            markPublished(workflow, next);
            return toVO(workflow, steps);
        }
        if (BizWorkflow.MODE_STEP.equals(mode(workflow))) {
            if (steps.isEmpty()) {
                throw new BizException("步骤编排为空，无法发布");
            }
            WorkflowStepValidationVO validation = stepValidator.validate(steps);
            if (!validation.isValid()) {
                throw new BizException("步骤编排校验未通过：" + String.join("；", validation.getErrors()));
            }
        } else {
            validateDefinition(definition, workflowId);
        }
        int next = Math.max(value(workflow.getVersionNo()), maxVersion(workflowId)) + 1;
        Snapshot snapshot = new Snapshot(workflow.getName(), workflow.getDescription(),
                workflow.getFailStrategy(), mode(workflow), definition, steps);
        recordVersion(workflowId, next, writeJson(snapshot), operator(), "发布编排");
        markPublished(workflow, next);
        return toVO(workflow, steps);
    }

    @Override
    public List<WorkflowVersionVO> versions(Long workflowId) {
        BizWorkflow workflow = require(workflowId);
        int current = value(workflow.getVersionNo());
        return versionMapper.selectList(new LambdaQueryWrapper<BizWorkflowVersion>()
                        .eq(BizWorkflowVersion::getWorkflowId, workflowId)
                        .orderByDesc(BizWorkflowVersion::getVersionNo))
                .stream().map(row -> {
                    WorkflowVersionVO vo = new WorkflowVersionVO();
                    vo.setId(row.getId());
                    vo.setVersionNo(row.getVersionNo());
                    vo.setOperator(row.getOperator());
                    vo.setRemark(row.getRemark());
                    vo.setCreateTime(row.getCreateTime());
                    vo.setCurrent(row.getVersionNo() != null && row.getVersionNo() == current);
                    return vo;
                }).toList();
    }

    @Override
    @Transactional
    public WorkflowVO rollback(Long workflowId, Integer versionNo) {
        BizWorkflow workflow = require(workflowId);
        if (versionNo == null) {
            throw new BizException("请选择要回滚的版本");
        }
        BizWorkflowVersion target = versionMapper.selectOne(new LambdaQueryWrapper<BizWorkflowVersion>()
                .eq(BizWorkflowVersion::getWorkflowId, workflowId)
                .eq(BizWorkflowVersion::getVersionNo, versionNo)
                .last("limit 1"));
        if (target == null) {
            throw new BizException("版本不存在：" + versionNo);
        }
        Snapshot snapshot = readSnapshot(target.getSnapshotJson());
        if (BizWorkflow.MODE_STEP.equals(snapshot.pipelineMode())) {
            WorkflowStepValidationVO validation = stepValidator.validate(snapshot.steps());
            if (!validation.isValid()) {
                throw new BizException("历史版本的步骤已不可发布：" + String.join("；", validation.getErrors()));
            }
        } else {
            validateDefinition(snapshot.definition(), workflowId);
        }
        applySnapshot(workflow, snapshot);
        int next = Math.max(value(workflow.getVersionNo()), maxVersion(workflowId)) + 1;
        recordVersion(workflowId, next, target.getSnapshotJson(), operator(), "回滚至 v" + versionNo);
        markPublished(workflow, next);
        return toVO(workflow, readSteps(workflowId));
    }

    @Override
    public List<WorkflowNodeLogVO> nodeLogs(Long runId) {
        if (runId == null) {
            throw new BizException("请指定运行记录");
        }
        BizWorkflowRun run = runMapper.selectById(runId);
        if (run == null) {
            throw new BizException("运行记录不存在");
        }
        return nodeLogMapper.selectList(new LambdaQueryWrapper<BizWorkflowNodeLog>()
                        .eq(BizWorkflowNodeLog::getRunId, runId)
                        .orderByAsc(BizWorkflowNodeLog::getStepOrder)
                        .orderByAsc(BizWorkflowNodeLog::getId))
                .stream().map(this::toNodeLogVO).toList();
    }

    // ============================================================
    // 内部方法
    // ============================================================

    private void applySnapshot(BizWorkflow workflow, Snapshot snapshot) {
        if (snapshot.name() != null && !snapshot.name().isBlank()) {
            workflow.setName(snapshot.name().trim());
        }
        workflow.setDescription(snapshot.description());
        workflow.setFailStrategy(defaultFailStrategy(snapshot.definition()));
        workflow.setDefinitionJson(writeJson(snapshot.definition()));
        workflow.setPipelineMode(BizWorkflow.MODE_STEP.equals(snapshot.pipelineMode())
                ? BizWorkflow.MODE_STEP : BizWorkflow.MODE_DAG);
        List<WorkflowStep> steps = snapshot.steps() == null ? new ArrayList<>() : new ArrayList<>(snapshot.steps());
        normalize(steps);
        replaceSteps(workflow.getId(), steps);
        workflow.setNodeCount(steps.isEmpty()
                ? (snapshot.definition() == null || snapshot.definition().getNodes() == null
                ? 0 : snapshot.definition().getNodes().size())
                : steps.size());
        workflow.setEdgeCount(snapshot.definition() == null || snapshot.definition().getEdges() == null
                ? 0 : snapshot.definition().getEdges().size());
        workflow.setUpdatedBy(operator());
        workflow.setUpdateTime(LocalDateTime.now());
    }

    private void markPublished(BizWorkflow workflow, int versionNo) {
        workflow.setStatus(BizWorkflow.STATUS_ENABLED);
        workflow.setVersionNo(versionNo);
        workflow.setVersion("V" + versionNo + ".0");
        workflow.setPublishedAt(LocalDateTime.now());
        workflow.setPublishedBy(operator());
        workflow.setUpdatedBy(operator());
        workflow.setUpdateTime(LocalDateTime.now());
        workflowMapper.updateById(workflow);
    }

    private void recordVersion(Long workflowId, int versionNo, String snapshotJson,
                               String operator, String remark) {
        BizWorkflowVersion version = new BizWorkflowVersion();
        version.setWorkflowId(workflowId);
        version.setVersionNo(versionNo);
        version.setSnapshotJson(snapshotJson);
        version.setOperator(operator);
        version.setRemark(remark);
        version.setCreateTime(LocalDateTime.now());
        versionMapper.insert(version);
    }

    private int maxVersion(Long workflowId) {
        return versionMapper.selectList(new LambdaQueryWrapper<BizWorkflowVersion>()
                        .eq(BizWorkflowVersion::getWorkflowId, workflowId))
                .stream().map(BizWorkflowVersion::getVersionNo)
                .filter(java.util.Objects::nonNull)
                .mapToInt(Integer::intValue).max().orElse(0);
    }

    private List<WorkflowStep> readSteps(Long workflowId) {
        return stepMapper.selectList(new LambdaQueryWrapper<BizWorkflowStep>()
                        .eq(BizWorkflowStep::getWorkflowId, workflowId)
                        .orderByAsc(BizWorkflowStep::getStepOrder)
                        .orderByAsc(BizWorkflowStep::getId))
                .stream().map(entity -> WorkflowStepConverter.toDomain(entity, objectMapper)).toList();
    }

    private void replaceSteps(Long workflowId, List<WorkflowStep> steps) {
        stepMapper.delete(new LambdaQueryWrapper<BizWorkflowStep>()
                .eq(BizWorkflowStep::getWorkflowId, workflowId));
        for (WorkflowStep step : steps) {
            stepMapper.insert(WorkflowStepConverter.toEntity(step, workflowId, objectMapper));
        }
    }

    private void normalize(List<WorkflowStep> steps) {
        for (int i = 0; i < steps.size(); i++) {
            WorkflowStep step = steps.get(i);
            step.setOrder((i + 1) * 10);
            if (step.getLayoutX() == null) {
                step.setLayoutX(160 + i * 260);
            }
            if (step.getLayoutY() == null) {
                step.setLayoutY(160);
            }
        }
    }

    /** 由步骤生成线性图形定义：节点标识即节点编码，边为相邻步骤。 */
    private WorkflowDefinition linearDefinition(BizWorkflow workflow, List<WorkflowStep> steps) {
        WorkflowDefinition definition = new WorkflowDefinition();
        definition.setName(workflow.getName());
        definition.setDescription(workflow.getDescription());
        definition.setFailStrategy(workflow.getFailStrategy());
        List<WorkflowNode> nodes = new ArrayList<>();
        List<WorkflowEdge> edges = new ArrayList<>();
        for (WorkflowStep step : steps) {
            WorkflowNode node = step.toNode();
            node.setFailStrategy(policyToStrategy(step.getPolicy()));
            nodes.add(node);
        }
        for (int i = 0; i + 1 < steps.size(); i++) {
            WorkflowEdge edge = new WorkflowEdge();
            edge.setFrom(steps.get(i).getNodeCode());
            edge.setTo(steps.get(i + 1).getNodeCode());
            edges.add(edge);
        }
        definition.setNodes(nodes);
        definition.setEdges(edges);
        return definition;
    }

    private String policyToStrategy(String policy) {
        String parsed = WorkflowNodePolicies.parse(policy);
        if (WorkflowNodePolicies.SKIP.equals(parsed)) {
            return "SKIP";
        }
        if (WorkflowNodePolicies.RETRY.equals(parsed)) {
            return "RETRY";
        }
        return null;
    }

    private void validateDefinition(WorkflowDefinition definition, Long workflowId) {
        WorkflowValidation validation = dslValidator.validate(definition, workflowId,
                id -> {
                    BizWorkflow child = workflowMapper.selectById(id);
                    return child == null ? null : readDefinition(child);
                });
        if (!validation.isValid()) {
            String issues = validation.getIssues().stream()
                    .filter(issue -> WorkflowIssue.ERROR.equals(issue.getLevel()))
                    .limit(5)
                    .map(WorkflowIssue::getMessage)
                    .reduce((left, right) -> left + "；" + right).orElse("未知错误");
            throw new BizException("流程 DSL 校验未通过：" + issues);
        }
    }

    private WorkflowStepDetailVO detail(BizWorkflow workflow, List<WorkflowStep> steps,
                                        List<String> conversionWarnings) {
        WorkflowStepDetailVO vo = new WorkflowStepDetailVO();
        vo.setWorkflowId(workflow.getId());
        vo.setPipelineMode(mode(workflow));
        List<WorkflowStepVO> rows = new ArrayList<>(steps.size());
        for (WorkflowStep step : steps) {
            rows.add(WorkflowStepConverter.toVO(step));
        }
        vo.setSteps(rows);
        vo.setValidation(stepValidator.validate(steps));
        vo.setConversionWarnings(conversionWarnings);
        return vo;
    }

    private WorkflowVO toVO(BizWorkflow workflow, List<WorkflowStep> steps) {
        WorkflowVO vo = new WorkflowVO();
        vo.setId(workflow.getId());
        vo.setName(workflow.getName());
        vo.setDescription(workflow.getDescription());
        vo.setStatus(workflow.getStatus());
        vo.setVersion(workflow.getVersion());
        vo.setPipelineMode(mode(workflow));
        vo.setVersionNo(workflow.getVersionNo());
        vo.setFailStrategy(workflow.getFailStrategy());
        vo.setNodeCount(workflow.getNodeCount());
        vo.setEdgeCount(workflow.getEdgeCount());
        vo.setPublishedBy(workflow.getPublishedBy());
        vo.setPublishedAt(workflow.getPublishedAt());
        vo.setSteps(steps == null ? new ArrayList<>()
                : steps.stream().map(WorkflowStepConverter::toVO).toList());
        vo.setUpdatedBy(workflow.getUpdatedBy());
        vo.setUpdateTime(workflow.getUpdateTime());
        return vo;
    }

    private WorkflowNodeLogVO toNodeLogVO(BizWorkflowNodeLog entity) {
        WorkflowNodeLogVO vo = new WorkflowNodeLogVO();
        vo.setId(entity.getId());
        vo.setRunId(entity.getRunId());
        vo.setTraceId(entity.getTraceId());
        vo.setNodeCode(entity.getNodeCode());
        vo.setNodeName(entity.getNodeName());
        vo.setStepOrder(entity.getStepOrder());
        vo.setStatus(entity.getStatus());
        vo.setInputSummary(entity.getInputSummary());
        vo.setOutputSummary(entity.getOutputSummary());
        vo.setErrorMessage(entity.getErrorMessage());
        vo.setDurationMs(entity.getDurationMs());
        vo.setStartTime(entity.getStartTime());
        return vo;
    }

    private String mode(BizWorkflow workflow) {
        return BizWorkflow.MODE_STEP.equals(workflow.getPipelineMode())
                ? BizWorkflow.MODE_STEP : BizWorkflow.MODE_DAG;
    }

    private String nodeName(WorkflowNode node) {
        return node.getName() == null || node.getName().isBlank() ? node.getType() : node.getName();
    }

    private String defaultFailStrategy(WorkflowDefinition definition) {
        return definition == null || definition.getFailStrategy() == null
                || definition.getFailStrategy().isBlank() ? "ABORT" : definition.getFailStrategy();
    }

    private BizWorkflow require(Long id) {
        BizWorkflow workflow = id == null ? null : workflowMapper.selectById(id);
        if (workflow == null) {
            throw new BizException("工作流不存在");
        }
        return workflow;
    }

    private WorkflowDefinition readDefinition(BizWorkflow workflow) {
        if (workflow.getDefinitionJson() == null || workflow.getDefinitionJson().isBlank()) {
            return new WorkflowDefinition();
        }
        try {
            WorkflowDefinition definition = objectMapper.readValue(
                    workflow.getDefinitionJson(), WorkflowDefinition.class);
            definition.setName(workflow.getName());
            return definition;
        } catch (JsonProcessingException e) {
            throw new BizException("流程定义解析失败：" + e.getMessage());
        }
    }

    private Snapshot readSnapshot(String json) {
        if (json == null || json.isBlank()) {
            throw new BizException("版本快照为空，无法回滚");
        }
        try {
            return objectMapper.readValue(json, Snapshot.class);
        } catch (JsonProcessingException e) {
            throw new BizException("版本快照解析失败：" + e.getMessage());
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new BizException("流程数据序列化失败：" + e.getMessage());
        }
    }

    private int value(Integer number) {
        return number == null ? 0 : number;
    }

    private String bump(String version) {
        if (version == null || !version.startsWith("V")) {
            return "V1.0";
        }
        String[] parts = version.substring(1).split("\\.");
        try {
            int major = Integer.parseInt(parts[0]);
            int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            return "V" + major + "." + (minor + 1);
        } catch (NumberFormatException e) {
            return "V1.0";
        }
    }

    private String operator() {
        LoginUser user = CurrentUserHolder.getOrNull();
        if (user == null) {
            return "系统";
        }
        return user.getRealName() == null || user.getRealName().isBlank()
                ? user.getUsername() : user.getRealName();
    }

    /** 发布快照结构，发布与回滚共用。 */
    public record Snapshot(String name, String description, String failStrategy, String pipelineMode,
                           WorkflowDefinition definition, List<WorkflowStep> steps) {
    }
}
