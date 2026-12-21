package cn.com.css.biz.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.SaveTaskRequest;
import cn.com.css.biz.dto.TaskDetailVO;
import cn.com.css.biz.dto.TaskVO;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.service.TaskService;
import cn.com.css.biz.service.TaskWorkflowGateway;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class TaskServiceImpl implements TaskService {

    private static final String EXEC_STATUS_NOT_STARTED = "NOT_STARTED";

    private final BizTaskMapper taskMapper;
    private final BizProjectMapper projectMapper;
    private final BizTaskProjectMapper taskProjectMapper;
    private final ObjectProvider<TaskWorkflowGateway> workflowGateway;

    @Override
    public PageResult<TaskVO> page(PageQuery query, String keyword, String publishStatus) {
        Page<TaskVO> page = new Page<>(query.safePageNum(), query.safePageSize());
        IPage<TaskVO> result = taskMapper.selectTaskPage(page, keyword, publishStatus);
        return PageResult.of(result.getTotal(), result.getRecords());
    }

    @Override
    public TaskDetailVO detail(Long id) {
        BizTask task = requireAccessible(id);
        TaskDetailVO vo = new TaskDetailVO();
        vo.setId(task.getId());
        vo.setName(task.getName());
        vo.setBatch(task.getBatch());
        vo.setExecMode(task.getExecMode());
        vo.setPublishStatus(task.getPublishStatus());
        vo.setProjectCount(task.getProjectCount());
        vo.setRemark(task.getRemark());
        vo.setConfigJson(task.getConfigJson());
        vo.setWorkflowId(task.getWorkflowId());
        vo.setProjectIds(taskProjectMapper.selectProjectIds(id));
        return vo;
    }

    @Transactional
    @Override
    public Long create(SaveTaskRequest request) {
        LoginUser user = CurrentUserHolder.get();
        List<Long> projectIds = normalizeIds(request.getProjectIds());
        validateProjects(projectIds);

        BizTask task = new BizTask();
        task.setName(request.getName().trim());
        task.setBatch(request.getBatch());
        task.setExecMode(request.getExecMode() == null ? "MANUAL" : request.getExecMode());
        task.setPublishStatus(BizTask.STATUS_DRAFT);
        task.setExecStatus(EXEC_STATUS_NOT_STARTED);
        task.setProjectCount(projectIds.size());
        task.setDeptId(user.getDeptId());
        task.setCreateBy(user.getUserId());
        task.setWorkflowId(requireRunnableWorkflow(request.getWorkflowId()));
        task.setRemark(request.getRemark());
        task.setConfigJson(request.getConfigJson());
        task.setCreateTime(LocalDateTime.now());
        task.setUpdateTime(LocalDateTime.now());
        taskMapper.insert(task);
        bindProjects(task.getId(), projectIds);
        return task.getId();
    }

    @Transactional
    @Override
    public void update(Long id, SaveTaskRequest request) {
        BizTask task = requireAccessible(id);
        ensureEditable(task);
        List<Long> projectIds = normalizeIds(request.getProjectIds());
        validateProjects(projectIds);
        Long workflowId = requireRunnableWorkflow(request.getWorkflowId());

        BizTask update = new BizTask();
        update.setId(id);
        update.setName(request.getName().trim());
        update.setBatch(request.getBatch());
        update.setExecMode(request.getExecMode() == null ? "MANUAL" : request.getExecMode());
        update.setRemark(request.getRemark());
        update.setConfigJson(request.getConfigJson());
        update.setProjectCount(projectIds.size());
        update.setUpdateTime(LocalDateTime.now());
        taskMapper.updateById(update);
        // updateById 忽略空值，解绑流程需显式置空
        if (workflowId == null) {
            taskMapper.update(null, new LambdaUpdateWrapper<BizTask>()
                    .eq(BizTask::getId, id)
                    .set(BizTask::getWorkflowId, null));
        } else {
            BizTask bind = new BizTask();
            bind.setId(id);
            bind.setWorkflowId(workflowId);
            taskMapper.updateById(bind);
        }

        taskProjectMapper.deleteByTaskId(id);
        bindProjects(id, projectIds);
    }

    @Override
    public void publish(Long id) {
        BizTask task = requireAccessible(id);
        if (BizTask.STATUS_PUBLISHED.equals(task.getPublishStatus())) {
            throw new BizException("任务已发布");
        }
        int count = task.getProjectCount() == null ? 0 : task.getProjectCount();
        if (count <= 0) {
            throw new BizException("请先为任务添加项目后再发布");
        }
        updateStatus(id, BizTask.STATUS_PUBLISHED);
    }

    @Override
    public void disable(Long id) {
        BizTask task = requireAccessible(id);
        if (!BizTask.STATUS_PUBLISHED.equals(task.getPublishStatus())) {
            throw new BizException("仅已发布任务可停用");
        }
        updateStatus(id, BizTask.STATUS_DISABLED);
    }

    @Transactional
    @Override
    public void delete(Long id) {
        BizTask task = requireAccessible(id);
        if (BizTask.STATUS_PUBLISHED.equals(task.getPublishStatus())) {
            throw new BizException("已发布任务需先停用后才能删除");
        }
        taskProjectMapper.deleteByTaskId(id);
        taskMapper.deleteById(id);
    }

    private void updateStatus(Long id, String publishStatus) {
        BizTask update = new BizTask();
        update.setId(id);
        update.setPublishStatus(publishStatus);
        update.setUpdateTime(LocalDateTime.now());
        taskMapper.updateById(update);
    }

    private void ensureEditable(BizTask task) {
        if (!BizTask.STATUS_DRAFT.equals(task.getPublishStatus())
                && !BizTask.STATUS_DISABLED.equals(task.getPublishStatus())) {
            throw new BizException("仅草稿或已停用任务可编辑");
        }
    }

    @Override
    public BizTask requireAccessible(Long id) {
        BizTask task = taskMapper.selectById(id);
        if (task == null) {
            throw new BizException("任务不存在");
        }
        LoginUser user = CurrentUserHolder.get();
        boolean admin = user.getRoles() != null && user.getRoles().contains("SYS_ADMIN");
        if (!admin && task.getDeptId() != null && !task.getDeptId().equals(user.getDeptId())) {
            throw new BizException("无权操作该任务");
        }
        return task;
    }

    private void bindProjects(Long taskId, List<Long> projectIds) {
        if (!projectIds.isEmpty()) {
            taskProjectMapper.insertBatch(taskId, projectIds);
        }
    }

    /**
     * 绑定前校验流程可执行：避免保存一个已停用或不可用的流程，执行时才失败。
     */
    private Long requireRunnableWorkflow(Long workflowId) {
        if (workflowId == null) {
            return null;
        }
        TaskWorkflowGateway gateway = workflowGateway.getIfAvailable();
        if (gateway == null) {
            throw new BizException("工作流模块未装配，暂不支持绑定执行流程");
        }
        String reason = gateway.checkRunnable(workflowId);
        if (reason != null) {
            throw new BizException(reason);
        }
        return workflowId;
    }

    private List<Long> normalizeIds(List<Long> ids) {
        if (ids == null) {
            return List.of();
        }
        return ids.stream().filter(Objects::nonNull).distinct().toList();
    }

    private void validateProjects(List<Long> projectIds) {
        if (projectIds.isEmpty()) {
            return;
        }
        Long count = projectMapper.selectCount(new LambdaQueryWrapper<BizProject>()
                .in(BizProject::getId, projectIds)
                .eq(BizProject::getStatus, 1));
        if (count == null || count != projectIds.size()) {
            throw new BizException("存在无效项目，请重新选择");
        }
    }
}
