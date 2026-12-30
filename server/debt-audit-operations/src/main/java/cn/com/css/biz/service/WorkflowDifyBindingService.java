package cn.com.css.biz.service;

import cn.com.css.biz.dify.DifyAppProvisionClient;
import cn.com.css.biz.dify.DifyConfig;
import cn.com.css.biz.dify.DifyConfigProvider;
import cn.com.css.biz.dto.WorkflowDifyAppVO;
import cn.com.css.biz.dto.WorkflowDifyBindRequest;
import cn.com.css.biz.dto.WorkflowDifyBindingVO;
import cn.com.css.biz.dto.WorkflowVO;
import cn.com.css.biz.entity.BizWorkflow;
import cn.com.css.biz.integration.IntegrationSecretCipher;
import cn.com.css.biz.mapper.BizWorkflowMapper;
import cn.com.css.common.exception.BizException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 维护本地工作流与独立 Dify 应用的一对一映射。
 *
 * <p>API Key 使用 {@link IntegrationSecretCipher} 加密落库；查询 VO 不返回密钥或密文。
 * Dify 应用创建是外部系统操作，不与本地数据库更新放在同一个事务里。
 */
@Service
@RequiredArgsConstructor
public class WorkflowDifyBindingService {

    private final BizWorkflowMapper workflowMapper;
    private final DifyAppProvisionClient provisionClient;
    private final IntegrationSecretCipher secretCipher;
    private final DifyConfigProvider configProvider;

    public WorkflowDifyBindingVO bind(Long workflowId, WorkflowDifyBindRequest request) {
        BizWorkflow workflow = require(workflowId);
        String requestedAppId = trim(request == null ? null : request.getAppId());
        String requestedApiKey = trim(request == null ? null : request.getApiKey());

        String appId = requestedAppId;
        boolean autoCreated = !StringUtils.hasText(appId);
        if (autoCreated) {
            DifyAppProvisionClient.CreatedApp app = provisionClient.createWorkflowApp(
                    workflow.getName() + " (#" + workflow.getId() + ")",
                    workflow.getDescription());
            appId = app.appId();
        } else {
            assertAppNotBoundToOtherWorkflow(appId, workflowId);
        }

        String apiKey = requestedApiKey;
        if (!StringUtils.hasText(apiKey)) {
            apiKey = provisionClient.createAppApiKey(appId);
        }
        // 自动创建的是空 Workflow App，Dify 需在画布首次加载时生成草稿；不在这里硬推与版本耦合的图 DSL。
        // 用户在 Dify 画布点击“发布”后，Service API 才能运行，前端嵌入页会保留该提示。
        if (apiKey.length() < 8) {
            throw new BizException("Dify API Key 长度不合法，请检查后重新填写");
        }

        workflow.setEngineType(BizWorkflow.ENGINE_DIFY);
        workflow.setDifyAppId(appId);
        workflow.setDifyApiKeyCipher(secretCipher.encrypt(apiKey));
        workflow.setDifyBoundTime(LocalDateTime.now());
        workflow.setUpdateTime(LocalDateTime.now());
        try {
            workflowMapper.updateById(workflow);
        } catch (DuplicateKeyException e) {
            throw new BizException("该 Dify 应用已绑定其他流程，不能重复绑定");
        }
        return toVO(workflow);
    }

    public WorkflowDifyBindingVO getBinding(Long workflowId) {
        return toVO(require(workflowId));
    }

    /**
     * 把「工作流应用」侧已存在的 Dify 应用接入本地流程台账：
     * 已接入则原样返回；未接入则新建一条已启用的 DIFY 流程并生成应用级 API Key，
     * 使任务配置页能直接选择在工作流应用页面创建的应用。
     */
    public WorkflowVO adopt(String appId) {
        String requested = trim(appId);
        if (requested.isEmpty()) {
            throw new BizException("缺少工作流应用 ID");
        }
        List<DifyAppProvisionClient.ConsoleApp> apps = provisionClient.listWorkflowApps();
        DifyAppProvisionClient.ConsoleApp target = apps.stream()
                .filter(app -> requested.equals(app.appId()))
                .findFirst()
                .orElseThrow(() -> new BizException("该工作流应用不存在或已删除，请刷新后重新选择"));
        BizWorkflow existing = workflowMapper.selectOne(new LambdaQueryWrapper<BizWorkflow>()
                .eq(BizWorkflow::getDifyAppId, requested)
                .last("limit 1"));
        if (existing != null) {
            return toWorkflowVO(existing);
        }

        String apiKey = provisionClient.createAppApiKey(requested);
        BizWorkflow workflow = new BizWorkflow();
        workflow.setName(availableName(target.name(), requested));
        workflow.setDescription(target.description());
        workflow.setStatus(BizWorkflow.STATUS_ENABLED);
        workflow.setVersion("V1.0");
        workflow.setPipelineMode(BizWorkflow.MODE_DAG);
        workflow.setEngineType(BizWorkflow.ENGINE_DIFY);
        workflow.setDifyAppId(requested);
        workflow.setDifyApiKeyCipher(secretCipher.encrypt(apiKey));
        workflow.setDifyBoundTime(LocalDateTime.now());
        workflow.setNodeCount(0);
        workflow.setEdgeCount(0);
        workflow.setCreateTime(LocalDateTime.now());
        workflow.setUpdateTime(LocalDateTime.now());
        workflowMapper.insert(workflow);
        return toWorkflowVO(workflow);
    }

    private WorkflowVO toWorkflowVO(BizWorkflow workflow) {
        WorkflowVO vo = new WorkflowVO();
        vo.setId(workflow.getId());
        vo.setName(workflow.getName());
        vo.setDescription(workflow.getDescription());
        vo.setStatus(workflow.getStatus());
        vo.setVersion(workflow.getVersion());
        vo.setEngineType(BizWorkflow.ENGINE_DIFY);
        vo.setDifyAppId(workflow.getDifyAppId());
        vo.setDifyReady(toVO(workflow).getReady());
        vo.setUpdateTime(workflow.getUpdateTime());
        return vo;
    }

    /** 流程名在租户内唯一，重名时追加应用 ID 前缀，避免接入被唯一索引阻断。 */
    private String availableName(String appName, String appId) {
        String base = StringUtils.hasText(appName) ? appName.trim() : "工作流应用 " + appId;
        if (!nameTaken(base, null)) {
            return base;
        }
        String suffix = appId.length() > 8 ? appId.substring(0, 8) : appId;
        String candidate = base + " (" + suffix + ")";
        return nameTaken(candidate, null) ? base + " (" + appId + ")" : candidate;
    }

    private boolean nameTaken(String name, Long excludeId) {
        LambdaQueryWrapper<BizWorkflow> wrapper = new LambdaQueryWrapper<BizWorkflow>()
                .eq(BizWorkflow::getName, name);
        if (excludeId != null) {
            wrapper.ne(BizWorkflow::getId, excludeId);
        }
        Long count = workflowMapper.selectCount(wrapper);
        return count != null && count > 0;
    }

    /**
     * 可选的 Dify 工作流应用：直接读控制台应用列表，并把已被其他流程占用的应用标注出来。
     * 控制台未配置账号或不可达时抛业务异常，由前端提示改用手动绑定。
     */
    public List<WorkflowDifyAppVO> listDifyApps() {
        List<DifyAppProvisionClient.ConsoleApp> apps = provisionClient.listWorkflowApps();
        if (apps.isEmpty()) {
            return List.of();
        }
        List<String> appIds = apps.stream().map(DifyAppProvisionClient.ConsoleApp::appId).toList();
        Map<String, BizWorkflow> bound = workflowMapper.selectList(new LambdaQueryWrapper<BizWorkflow>()
                        .in(BizWorkflow::getDifyAppId, appIds))
                .stream()
                .collect(Collectors.toMap(BizWorkflow::getDifyAppId, item -> item, (left, right) -> left));
        return apps.stream().map(app -> {
            WorkflowDifyAppVO vo = new WorkflowDifyAppVO();
            vo.setAppId(app.appId());
            vo.setName(app.name());
            vo.setMode(app.mode());
            vo.setDescription(app.description());
            vo.setUpdatedAt(app.updatedAt());
            BizWorkflow owner = bound.get(app.appId());
            if (owner != null) {
                vo.setBoundWorkflowId(owner.getId());
                vo.setBoundWorkflowName(owner.getName());
            }
            return vo;
        }).toList();
    }

    public WorkflowDifyBindingVO toVO(BizWorkflow workflow) {
        DifyConfig config = configProvider.current();
        String appId = trim(workflow.getDifyAppId());
        boolean keyReady = StringUtils.hasText(secretCipher.decrypt(workflow.getDifyApiKeyCipher()));
        WorkflowDifyBindingVO vo = new WorkflowDifyBindingVO();
        vo.setWorkflowId(workflow.getId());
        vo.setEngineType(StringUtils.hasText(workflow.getEngineType())
                ? workflow.getEngineType() : BizWorkflow.ENGINE_LOCAL);
        vo.setAppId(appId);
        vo.setEmbedUrl(StringUtils.hasText(appId) ? config.embedUrl(appId) : "");
        vo.setReady(config.enabled() && StringUtils.hasText(appId) && keyReady);
        vo.setBoundTime(workflow.getDifyBoundTime());
        return vo;
    }

    /** 供执行层取得解密后的应用密钥；不要把返回值传递到前端或日志。 */
    public ResolvedCredential resolveCredential(BizWorkflow workflow) {
        String appId = trim(workflow.getDifyAppId());
        String apiKey = secretCipher.decrypt(workflow.getDifyApiKeyCipher());
        if (!StringUtils.hasText(appId) || !StringUtils.hasText(apiKey)) {
            throw new BizException("当前流程的 Dify 应用绑定或 API Key 不完整，请重新绑定 Dify 应用");
        }
        return new ResolvedCredential(appId, apiKey);
    }

    /** 按流程 ID 解析 DIFY 流程的应用凭证；LOCAL 流程返回 null 以兼容全局 Dify 应用。 */
    public ResolvedCredential findDifyCredential(Long workflowId) {
        if (workflowId == null) {
            return null;
        }
        BizWorkflow workflow = workflowMapper.selectById(workflowId);
        if (!isDifyEngine(workflow)) {
            return null;
        }
        return resolveCredential(workflow);
    }

    public boolean isDifyEngine(BizWorkflow workflow) {
        return workflow != null && BizWorkflow.ENGINE_DIFY.equalsIgnoreCase(trim(workflow.getEngineType()));
    }

    private void assertAppNotBoundToOtherWorkflow(String appId, Long workflowId) {
        Long count = workflowMapper.selectCount(new LambdaQueryWrapper<BizWorkflow>()
                .eq(BizWorkflow::getDifyAppId, appId)
                .ne(BizWorkflow::getId, workflowId));
        if (count != null && count > 0) {
            throw new BizException("该 Dify 应用已绑定其他流程，不能重复绑定");
        }
    }

    private BizWorkflow require(Long workflowId) {
        if (workflowId == null) {
            throw new BizException("缺少流程 ID");
        }
        BizWorkflow workflow = workflowMapper.selectById(workflowId);
        if (workflow == null) {
            throw new BizException("工作流不存在：" + workflowId);
        }
        return workflow;
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    public record ResolvedCredential(String appId, String apiKey) {
    }
}
