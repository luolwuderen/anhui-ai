package cn.com.css.biz.service;

import cn.com.css.biz.dto.DifyConfigVO;
import cn.com.css.biz.dto.DifyConnectivityVO;
import cn.com.css.biz.dto.DifyRunRequest;
import cn.com.css.biz.dto.DifyRunVO;

import java.util.List;
import java.util.Map;

/**
 * Dify 工作流编排接入：配置下发、连通性探测、试运行与运行记录。
 * 运行结果如实落库（含 Dify 出参与逐节点结果），调用失败不伪造成功。
 */
public interface DifyWorkflowService {

    /** 编排页配置：嵌入地址、是否可用与降级提示。 */
    DifyConfigVO config();

    /** 连通性探测：调用 Dify 参数接口验证地址与密钥。 */
    DifyConnectivityVO connectivity();

    /** 阻塞模式试运行，运行记录落 biz_workflow_dify_run。 */
    DifyRunVO run(DifyRunRequest request);

    /**
     * 任务/事件桥接异步提交：先落 RUNNING 记录并返回 Dify 运行记录 ID，
     * 执行结束后发布工作流终态事件给任务回写监听器。
     */
    Long submitTaskRun(Long workflowId, Map<String, Object> inputs, String bizType, Long bizId);

    /** 运行记录列表：workflowId 为空时返回最近的记录。 */
    List<DifyRunVO> runs(Long workflowId, Integer limit);

    /** 运行详情：含出参与逐节点执行结果。 */
    DifyRunVO detail(Long id);
}
