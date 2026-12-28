package cn.com.css.biz.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dify.DifyClientException;
import cn.com.css.biz.dify.DifyConfig;
import cn.com.css.biz.dify.DifyConfigProvider;
import cn.com.css.biz.dify.DifyWorkflowClient;
import cn.com.css.biz.dto.DifyConfigVO;
import cn.com.css.biz.dto.DifyConnectivityVO;
import cn.com.css.biz.dto.DifyRunRequest;
import cn.com.css.biz.dto.DifyRunVO;
import cn.com.css.biz.entity.BizWorkflowDifyRun;
import cn.com.css.biz.mapper.BizWorkflowDifyRunMapper;
import cn.com.css.biz.service.DifyWorkflowService;
import cn.com.css.biz.service.WorkflowDifyBindingService;
import cn.com.css.biz.workflow.engine.WorkflowRunResult;
import cn.com.css.biz.workflow.trigger.WorkflowRunFinishedEvent;
import cn.com.css.common.exception.BizException;
import cn.com.css.common.tenant.TenantContext;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadLocalRandom;

/**
 * {@link DifyWorkflowService} 的默认实现：透明转发 Dify 工作流接口，运行结果落库。
 */
@Service
public class DifyWorkflowServiceImpl implements DifyWorkflowService {

    private static final Logger log = LoggerFactory.getLogger(DifyWorkflowService.class);
    private static final DateTimeFormatter RUN_NO_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final int ERROR_LIMIT = 1000;
    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 200;

    private final DifyConfigProvider configProvider;
    private final DifyWorkflowClient client;
    private final BizWorkflowDifyRunMapper runMapper;
    private final ObjectMapper objectMapper;
    private final WorkflowDifyBindingService bindingService;
    private final ApplicationEventPublisher eventPublisher;
    private final Executor taskExecutor;

    public DifyWorkflowServiceImpl(DifyConfigProvider configProvider,
                                   DifyWorkflowClient client,
                                   BizWorkflowDifyRunMapper runMapper,
                                   ObjectMapper objectMapper,
                                   WorkflowDifyBindingService bindingService,
                                   ApplicationEventPublisher eventPublisher,
                                   @Qualifier("taskRunExecutor") Executor taskExecutor) {
        this.configProvider = configProvider;
        this.client = client;
        this.runMapper = runMapper;
        this.objectMapper = objectMapper;
        this.bindingService = bindingService;
        this.eventPublisher = eventPublisher;
        this.taskExecutor = taskExecutor;
    }

    @Override
    public DifyConfigVO config() {
        DifyConfig config = configProvider.current();
        DifyConfigVO vo = new DifyConfigVO();
        vo.setEnabled(config.enabled());
        vo.setConsoleBaseUrl(config.consoleBaseUrl());
        vo.setApiBaseUrl(config.apiBaseUrl());
        vo.setAppId(config.appId());
        vo.setApiKeyConfigured(!config.apiKey().isEmpty());
        vo.setUser(config.user());
        vo.setTimeoutSeconds(config.timeoutSeconds());
        vo.setEmbedUrl(config.embedUrl());
        vo.setReady(config.enabled() && config.configured());
        vo.setProxyEnabled(config.proxyEnabled());
        vo.setProxyTarget(config.proxyTarget());
        vo.setProxyStripPrefix(config.proxyStripPrefix());
        vo.setToolTokenConfigured(config.toolEnabled());
        vo.setNotice(notice(config));
        return vo;
    }

    @Override
    public DifyConnectivityVO connectivity() {
        DifyConfig config = configProvider.current();
        DifyConnectivityVO vo = new DifyConnectivityVO();
        if (!config.configured()) {
            vo.setOk(false);
            vo.setMessage("未配置 Dify：请在「系统管理 / 参数配置」填写 API 地址、应用ID 与密钥");
            return vo;
        }
        long start = System.currentTimeMillis();
        try {
            JsonNode parameters = client.parameters(config);
            vo.setOk(true);
            int inputs = parameters.path("user_input_form").isArray()
                    ? parameters.path("user_input_form").size() : 0;
            vo.setMessage("连接正常，应用参数已返回（输入项 " + inputs + " 个）");
        } catch (DifyClientException e) {
            vo.setOk(false);
            vo.setMessage(e.getMessage());
        } finally {
            vo.setElapsedMs(System.currentTimeMillis() - start);
        }
        return vo;
    }

    @Override
    public DifyRunVO run(DifyRunRequest request) {
        Long workflowId = request == null ? null : request.getWorkflowId();
        ResolvedRuntime runtime = resolveRuntime(workflowId);
        Map<String, Object> inputs = normalizeInputs(request == null ? null : request.getInputs());

        BizWorkflowDifyRun row = newRow(workflowId, runtime.config(), inputs);
        if (request != null) {
            row.setBizType(trimToNull(request.getBizType()));
            row.setBizId(request.getBizId());
        }
        runMapper.insert(row);

        invokeAndStore(row, runtime.config(), inputs);
        if ("FAILED".equals(row.getStatus())) {
            throw new BizException(row.getErrorMessage() == null
                    ? "Dify 工作流执行失败" : row.getErrorMessage());
        }
        return toVO(row);
    }

    @Override
    public Long submitTaskRun(Long workflowId, Map<String, Object> rawInputs, String bizType, Long bizId) {
        if (workflowId == null) {
            throw new BizException("任务执行缺少本地流程 ID");
        }
        ResolvedRuntime runtime = resolveRuntime(workflowId);
        Map<String, Object> inputs = normalizeInputs(rawInputs);
        BizWorkflowDifyRun row = newRow(workflowId, runtime.config(), inputs);
        row.setBizType(trimToNull(bizType));
        row.setBizId(bizId);
        runMapper.insert(row);
        Long runId = row.getId();

        taskExecutor.execute(() -> TenantContext.platform(() -> {
            invokeAndStore(row, runtime.config(), inputs);
            publishFinished(row);
        }));
        return runId;
    }

    private ResolvedRuntime resolveRuntime(Long workflowId) {
        DifyConfig globalConfig = configProvider.current();
        WorkflowDifyBindingService.ResolvedCredential credential =
                bindingService.findDifyCredential(workflowId);
        DifyConfig config = credential == null ? globalConfig
                : globalConfig.withAppCredential(credential.appId(), credential.apiKey());
        if (!config.configured()) {
            if (credential != null) {
                throw new BizException("当前流程的 Dify 应用凭证不完整，请重新绑定 Dify 应用");
            }
            throw new BizException("Dify 未配置：请在「系统管理 / 参数配置」填写 dify.api.base-url、dify.app.id 与 dify.api.key，"
                    + "或在流程列表为指定流程绑定独立 Dify 应用");
        }
        return new ResolvedRuntime(config, credential);
    }

    private BizWorkflowDifyRun newRow(Long workflowId, DifyConfig config, Map<String, Object> inputs) {
        BizWorkflowDifyRun row = new BizWorkflowDifyRun();
        row.setRunNo(nextRunNo());
        row.setWorkflowId(workflowId);
        row.setAppId(config.appId());
        row.setResponseMode("blocking");
        row.setStatus("RUNNING");
        row.setInputsJson(writeJson(inputs));
        row.setOperator(operatorName());
        return row;
    }

    private void invokeAndStore(BizWorkflowDifyRun row, DifyConfig config, Map<String, Object> inputs) {
        long start = System.currentTimeMillis();
        try {
            JsonNode response = client.runWorkflow(config, inputs);
            long elapsed = System.currentTimeMillis() - start;
            JsonNode data = response.path("data");
            row.setTaskId(text(response, "task_id"));
            row.setDifyRunId(text(response, "workflow_run_id"));
            row.setStatus(mapStatus(text(data, "status")));
            row.setOutputsJson(data.has("outputs") ? data.path("outputs").toString() : null);
            row.setStepsJson(data.has("steps") ? data.path("steps").toString() : null);
            row.setErrorMessage(trim(data.has("error") ? data.path("error").asText("") : ""));
            row.setElapsedMs(elapsed);
            row.setTotalTokens(data.path("total_tokens").isNumber() ? data.path("total_tokens").asLong() : null);
            row.setTotalSteps(data.path("total_steps").isNumber() ? data.path("total_steps").asInt() : null);
        } catch (RuntimeException e) {
            row.setStatus("FAILED");
            row.setErrorMessage(trim(e.getMessage()));
            row.setElapsedMs(System.currentTimeMillis() - start);
            log.warn("Dify 工作流执行失败 runNo={}：{}", row.getRunNo(), e.getMessage());
        } finally {
            row.setUpdateTime(LocalDateTime.now());
            runMapper.updateById(row);
        }
    }

    private void publishFinished(BizWorkflowDifyRun row) {
        if (row.getBizType() == null || row.getBizId() == null) {
            return;
        }
        boolean succeeded = "SUCCEEDED".equals(row.getStatus());
        Map<String, Object> outputs = readMap(row.getOutputsJson());
        WorkflowRunFinishedEvent event = new WorkflowRunFinishedEvent(
                row.getId(), row.getWorkflowId(), row.getBizType(), row.getBizId(),
                succeeded ? WorkflowRunResult.SUCCESS : WorkflowRunResult.FAILED,
                row.getErrorMessage(), outputs);
        try {
            eventPublisher.publishEvent(event);
        } catch (RuntimeException e) {
            log.warn("Dify 运行终态事件处理失败 difyRunId={}：{}", row.getId(), e.getMessage());
        }
    }

    private Map<String, Object> normalizeInputs(Map<String, Object> raw) {
        Map<String, Object> inputs = raw == null ? new LinkedHashMap<>() : new LinkedHashMap<>(raw);
        Object projectId = firstPresent(inputs.get("project_id"), inputs.get("projectId"));
        if (projectId == null) {
            Object projectIds = inputs.get("projectIds");
            if (projectIds instanceof List<?> list && !list.isEmpty()) {
                projectId = list.get(0);
            }
        }
        if (projectId != null) {
            inputs.put("project_id", String.valueOf(projectId));
        }
        Object ruleCodes = firstPresent(inputs.get("rule_codes"), inputs.get("ruleCodes"));
        if (ruleCodes != null) {
            inputs.put("rule_codes", ruleCodes);
        }
        return inputs;
    }

    private static Object firstPresent(Object... values) {
        if (values == null) {
            return null;
        }
        for (Object value : values) {
            if (value != null && !value.toString().isBlank()) {
                return value;
            }
        }
        return null;
    }

    private record ResolvedRuntime(DifyConfig config,
                                   WorkflowDifyBindingService.ResolvedCredential credential) {
    }

    @Override
    public List<DifyRunVO> runs(Long workflowId, Integer limit) {
        int size = limit == null ? DEFAULT_LIMIT : Math.min(MAX_LIMIT, Math.max(1, limit));
        LambdaQueryWrapper<BizWorkflowDifyRun> wrapper = new LambdaQueryWrapper<BizWorkflowDifyRun>()
                .eq(workflowId != null, BizWorkflowDifyRun::getWorkflowId, workflowId)
                .orderByDesc(BizWorkflowDifyRun::getId)
                .last("limit " + size);
        List<DifyRunVO> list = new ArrayList<>();
        for (BizWorkflowDifyRun row : runMapper.selectList(wrapper)) {
            list.add(toVO(row));
        }
        return list;
    }

    @Override
    public DifyRunVO detail(Long id) {
        BizWorkflowDifyRun row = id == null ? null : runMapper.selectById(id);
        if (row == null) {
            throw new BizException("运行记录不存在");
        }
        return toVO(row);
    }

    private String notice(DifyConfig config) {
        if (!config.enabled()) {
            return "未启用 Dify 编排（dify.enabled=false），请先开启后再进入流程编排";
        }
        if (!config.configured()) {
            List<String> missing = new ArrayList<>();
            if (config.apiBaseUrl().isEmpty()) {
                missing.add("dify.api.base-url");
            }
            if (config.appId().isEmpty()) {
                missing.add("dify.app.id");
            }
            if (config.apiKey().isEmpty()) {
                missing.add("dify.api.key");
            }
            return "已启用 Dify，但缺少参数：" + String.join("、", missing) + "，配置后才能嵌入与运行";
        }
        if (config.proxyEnabled()) {
            return config.proxyRoot().isEmpty()
                    ? "已开启同源代理，但缺少 dify.proxy.target 与控制台地址，无法嵌入编排页（仍可试运行）" : "";
        }
        if (config.consoleBaseUrl().isEmpty()) {
            return "已配置运行参数，但缺少 dify.console.base-url，无法嵌入编排页（仍可试运行）";
        }
        return "";
    }

    private DifyRunVO toVO(BizWorkflowDifyRun row) {
        DifyRunVO vo = new DifyRunVO();
        vo.setId(row.getId());
        vo.setRunNo(row.getRunNo());
        vo.setWorkflowId(row.getWorkflowId());
        vo.setBizType(row.getBizType());
        vo.setBizId(row.getBizId());
        vo.setAppId(row.getAppId());
        vo.setTaskId(row.getTaskId());
        vo.setDifyRunId(row.getDifyRunId());
        vo.setResponseMode(row.getResponseMode());
        vo.setStatus(row.getStatus());
        vo.setInputs(readMap(row.getInputsJson()));
        vo.setOutputs(readMap(row.getOutputsJson()));
        vo.setSteps(readSteps(row.getStepsJson()));
        vo.setErrorMessage(row.getErrorMessage());
        vo.setElapsedMs(row.getElapsedMs());
        vo.setTotalTokens(row.getTotalTokens());
        vo.setTotalSteps(row.getTotalSteps());
        vo.setOperator(row.getOperator());
        vo.setCreateTime(row.getCreateTime());
        return vo;
    }

    private Map<String, Object> readMap(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (Exception e) {
            log.debug("Dify 运行 JSON 解析失败，按空对象返回：{}", e.getMessage());
            return new LinkedHashMap<>();
        }
    }

    private List<Map<String, Object>> readSteps(String json) {
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<Map<String, Object>>>() {
            });
        } catch (Exception e) {
            log.debug("Dify 节点结果解析失败，按空列表返回：{}", e.getMessage());
            return new ArrayList<>();
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return "{}";
        }
    }

    private static String mapStatus(String status) {
        if (status == null || status.isBlank()) {
            return "FAILED";
        }
        return switch (status.trim().toLowerCase()) {
            case "succeeded" -> "SUCCEEDED";
            case "failed" -> "FAILED";
            case "stopped" -> "STOPPED";
            case "running" -> "RUNNING";
            default -> status.trim().toUpperCase();
        };
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : value.asText();
    }

    private static String trim(String message) {
        String value = trimToNull(message);
        if (value == null) {
            return null;
        }
        return value.length() <= ERROR_LIMIT ? value : value.substring(0, ERROR_LIMIT);
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static String nextRunNo() {
        return "DF" + LocalDateTime.now().format(RUN_NO_FORMAT)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }

    private static String operatorName() {
        LoginUser user = CurrentUserHolder.getOrNull();
        if (user == null) {
            return "系统";
        }
        return user.getRealName() == null || user.getRealName().isBlank()
                ? user.getUsername() : user.getRealName();
    }
}
