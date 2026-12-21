package cn.com.css.biz.service;

import cn.com.css.biz.dto.WorkflowNodeLogVO;
import cn.com.css.biz.dto.WorkflowNodeSpecVO;
import cn.com.css.biz.dto.WorkflowStepDetailVO;
import cn.com.css.biz.dto.WorkflowStepSaveRequest;
import cn.com.css.biz.dto.WorkflowVO;
import cn.com.css.biz.dto.WorkflowVersionVO;

import java.util.List;

/**
 * 有序步骤编排服务：节点目录、步骤维护与校验、编排模式切换、发布快照与版本回滚、节点执行轨迹查询。
 *
 * <p>步骤模式下执行顺序由步骤列表决定（与图形编排的 edges 分离）；
 * 发布与回滚都会写入版本快照，版本号按流程单调递增，保证可追溯。
 */
public interface WorkflowDesignService {

    /** 节点目录：节点编码、显示名、用途、默认失败策略、依赖与产出的上下文键。 */
    List<WorkflowNodeSpecVO> nodeCatalog();

    /** 当前步骤列表与校验结果。 */
    WorkflowStepDetailVO steps(Long workflowId);

    /** 由当前图形定义生成步骤草案（不落库），返回忽略的节点等提示。 */
    WorkflowStepDetailVO convert(Long workflowId);

    /** 全量保存步骤：保存即校验，保存后编排模式切换为 STEP 并生成线性图形定义。 */
    WorkflowStepDetailVO saveSteps(Long workflowId, WorkflowStepSaveRequest request);

    /** 切换编排模式：STEP 要求已保存且校验通过的步骤，DAG 直接切换。 */
    WorkflowVO switchMode(Long workflowId, String mode);

    /** 发布：校验当前编排后写入版本快照并置为已启用。 */
    WorkflowVO publish(Long workflowId);

    /** 发布版本列表，按版本号倒序。 */
    List<WorkflowVersionVO> versions(Long workflowId);

    /** 回滚：恢复历史版本的编排并以新版本号重新发布。 */
    WorkflowVO rollback(Long workflowId, Integer versionNo);

    /** 节点执行轨迹：按运行编号返回逐步骤状态、输入输出摘要与耗时。 */
    List<WorkflowNodeLogVO> nodeLogs(Long runId);
}
