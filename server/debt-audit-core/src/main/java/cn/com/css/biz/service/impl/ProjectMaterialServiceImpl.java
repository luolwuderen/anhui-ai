package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.ProjectMaterialVO;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizProjectFile;
import cn.com.css.biz.event.ProjectDataReadyEvent;
import cn.com.css.biz.mapper.BizProjectFileMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.service.ProjectMaterialService;
import cn.com.css.common.exception.BizException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * {@link ProjectMaterialService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ProjectMaterialServiceImpl implements ProjectMaterialService {

    private static final DateTimeFormatter KEY_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final BizProjectMapper projectMapper;
    private final BizProjectFileMapper fileMapper;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public ProjectMaterialVO materials(Long projectId) {
        BizProject project = requireProject(projectId);
        return build(project);
    }

    @Override
    public ProjectMaterialVO add(Long projectId, String fileName, String fileSize, Integer requiredFlag) {
        BizProject project = requireProject(projectId);
        if (fileName == null || fileName.isBlank()) {
            throw new BizException("材料名称不能为空");
        }
        boolean completedBefore = completed(projectId);
        BizProjectFile file = new BizProjectFile();
        file.setProjectId(projectId);
        file.setFileName(fileName.trim());
        file.setFileSize(fileSize);
        file.setRequiredFlag(requiredFlag != null && requiredFlag == 1 ? 1 : 0);
        // 新增条目默认未上传，由登记人后续标记
        file.setUploadedFlag(0);
        file.setSort(nextSort(projectId));
        fileMapper.insert(file);
        return afterMutation(project, completedBefore);
    }

    @Override
    public ProjectMaterialVO markUploaded(Long projectId, Long fileId, boolean uploaded) {
        BizProject project = requireProject(projectId);
        BizProjectFile file = requireFile(projectId, fileId);
        boolean completedBefore = completed(projectId);
        BizProjectFile update = new BizProjectFile();
        update.setId(file.getId());
        update.setUploadedFlag(uploaded ? 1 : 0);
        fileMapper.updateById(update);
        return afterMutation(project, completedBefore);
    }

    @Override
    public ProjectMaterialVO remove(Long projectId, Long fileId) {
        BizProject project = requireProject(projectId);
        requireFile(projectId, fileId);
        boolean completedBefore = completed(projectId);
        fileMapper.deleteById(fileId);
        return afterMutation(project, completedBefore);
    }

    private ProjectMaterialVO afterMutation(BizProject project, boolean completedBefore) {
        List<BizProjectFile> files = fileMapper.selectList(new LambdaQueryWrapper<BizProjectFile>()
                .eq(BizProjectFile::getProjectId, project.getId())
                .orderByAsc(BizProjectFile::getSort));
        int required = countRequired(files);
        int uploaded = countUploadedRequired(files);
        Integer completeness = completeness(required, uploaded);
        persistCompleteness(project.getId(), completeness);
        project.setMaterialCompleteness(completeness);

        boolean completedAfter = required > 0 && uploaded == required;
        if (!completedBefore && completedAfter) {
            publish(project);
        }
        return build(project, files);
    }

    /** 材料补齐事件：项目级事件，事件键带补齐时间，供任务侧幂等去重。 */
    private void publish(BizProject project) {
        String key = "PROJECT-" + project.getId() + "-" + LocalDateTime.now().format(KEY_TIME);
        try {
            eventPublisher.publishEvent(new ProjectDataReadyEvent(
                    ProjectDataReadyEvent.MATERIAL_READY, key, project.getProjectName(),
                    null, 1, 0, project.getId(), LocalDateTime.now()));
            log.info("项目 {} 申报材料已补齐，发布事件 {}", project.getId(), key);
        } catch (RuntimeException e) {
            // 事件发布失败不影响材料登记本身，只记录告警
            log.warn("项目 {} 材料补齐事件发布失败：{}", project.getId(), e.getMessage());
        }
    }

    private ProjectMaterialVO build(BizProject project) {
        List<BizProjectFile> files = fileMapper.selectList(new LambdaQueryWrapper<BizProjectFile>()
                .eq(BizProjectFile::getProjectId, project.getId())
                .orderByAsc(BizProjectFile::getSort));
        return build(project, files);
    }

    private ProjectMaterialVO build(BizProject project, List<BizProjectFile> files) {
        int required = countRequired(files);
        int uploaded = countUploadedRequired(files);
        ProjectMaterialVO vo = new ProjectMaterialVO();
        vo.setProjectId(project.getId());
        vo.setProjectName(project.getProjectName());
        vo.setRequiredCount(required);
        vo.setUploadedRequiredCount(uploaded);
        vo.setCompleted(required > 0 && uploaded == required);
        vo.setFiles(files);
        return vo;
    }

    private int countRequired(List<BizProjectFile> files) {
        return (int) files.stream()
                .filter(file -> Integer.valueOf(1).equals(file.getRequiredFlag()))
                .count();
    }

    private int countUploadedRequired(List<BizProjectFile> files) {
        return (int) files.stream()
                .filter(file -> Integer.valueOf(1).equals(file.getRequiredFlag())
                        && Integer.valueOf(1).equals(file.getUploadedFlag()))
                .count();
    }

    private Integer completeness(int required, int uploaded) {
        if (required == 0) {
            return null;
        }
        return (int) Math.round(100.0 * uploaded / required);
    }

    private void persistCompleteness(Long projectId, Integer completeness) {
        projectMapper.update(null, new LambdaUpdateWrapper<BizProject>()
                .eq(BizProject::getId, projectId)
                .set(BizProject::getMaterialCompleteness, completeness));
    }

    /** 补齐口径：存在必传材料且全部已上传；没有必传材料视为未补齐，不触发事件。 */
    private boolean completed(Long projectId) {
        List<BizProjectFile> files = fileMapper.selectList(new LambdaQueryWrapper<BizProjectFile>()
                .eq(BizProjectFile::getProjectId, projectId));
        int required = countRequired(files);
        int uploaded = countUploadedRequired(files);
        return required > 0 && uploaded == required;
    }

    private BizProject requireProject(Long projectId) {
        BizProject project = projectId == null ? null : projectMapper.selectById(projectId);
        if (project == null) {
            throw new BizException("项目不存在");
        }
        return project;
    }

    private BizProjectFile requireFile(Long projectId, Long fileId) {
        BizProjectFile file = fileId == null ? null : fileMapper.selectById(fileId);
        if (file == null || !projectId.equals(file.getProjectId())) {
            throw new BizException("材料记录不存在");
        }
        return file;
    }

    private int nextSort(Long projectId) {
        Long count = fileMapper.selectCount(new LambdaQueryWrapper<BizProjectFile>()
                .eq(BizProjectFile::getProjectId, projectId));
        return count == null ? 0 : count.intValue();
    }
}
