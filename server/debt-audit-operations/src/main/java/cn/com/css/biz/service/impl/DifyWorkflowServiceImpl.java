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
import cn.com.css.common.exception.BizException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * {@link DifyWorkflowService} 的默认实现：透明转发 Dify 工作流接口，运行结果落库。
 */
@Service
@RequiredArgsConstructor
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
        DifyConfig config = configProvider.current();
        if (!config.configured()) {
            throw new BizException("Dify 未配置：请在「系统管理 / 参数配置」填写 dify.api.base-url、dify.app.id 与 dify.api.key");
        }
        Map<String, Object> inputs = request == null || request.getInputs() == null
                ? new LinkedHashMap<>() : request.getInputs();
        Long workflowId = request == null ? null : request.getWorkflowId();

        BizWorkflowDifyRun row = new BizWorkflowDifyRun();
        row.setRunNo(nextRunNo());
        row.setWorkflowId(workflowId);
        row.setAppId(config.appId());
        row.setResponseMode("blocking");
        row.setStatus("RUNNING");
        row.setInputsJson(writeJson(inputs));
        row.setOperator(operatorName());
        runMapper.insert(row);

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
            row.setUpdateTime(LocalDateTime.now());
            runMapper.updateById(row);
            return toVO(row);
        } catch (DifyClientException e) {
            row.setStatus("FAILED");
            row.setErrorMessage(trim(e.getMessage()));
            row.setElapsedMs(System.currentTimeMillis() - start);
            row.setUpdateTime(LocalDateTime.now());
            runMapper.updateById(row);
            log.warn("Dify 试运行失败 runNo={}：{}", row.getRunNo(), e.getMessage());
            throw new BizException(e.getMessage());
        }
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
            return "未启用 Dify 编排（dify.enabled=false），流程编排仍使用本地引擎";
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
        if (message == null || message.isBlank()) {
            return null;
        }
        return message.length() <= ERROR_LIMIT ? message : message.substring(0, ERROR_LIMIT);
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
