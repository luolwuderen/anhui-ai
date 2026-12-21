package cn.com.css.biz.workflow.node;

import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.engine.WorkflowNodeHandler;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 接入节点：归一化流程入参（项目标识、材料文件列表），能命中项目库时补齐项目基础信息。
 * 项目不存在或未提供时如实标注 projectFound=false，不补造项目字段。
 */
@Component
public class InputNodeHandler implements WorkflowNodeHandler {

    private final BizProjectMapper projectMapper;

    public InputNodeHandler(BizProjectMapper projectMapper) {
        this.projectMapper = projectMapper;
    }

    @Override
    public Set<String> types() {
        return Set.of(WorkflowNodeTypes.INPUT);
    }

    @Override
    public String label() {
        return "数据接入";
    }

    @Override
    public String description() {
        return "归一化流程入参：项目标识、材料文件列表，能命中项目库时补齐项目基础信息";
    }

    @Override
    public Set<String> produces() {
        return Set.of("files", "projectFound");
    }

    @Override
    public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input, Map<String, Object> context) {
        Map<String, Object> output = NodeSupport.passthrough(input);
        Long projectId = NodeSupport.longValue(input.get("projectId"));
        String projectCode = NodeSupport.text(input.get("projectCode"));
        BizProject project = projectId == null ? null : projectMapper.selectById(projectId);
        if (project == null && projectCode != null) {
            project = projectMapper.selectOne(new LambdaQueryWrapper<BizProject>()
                    .eq(BizProject::getProjectCode, projectCode)
                    .last("limit 1"));
        }
        if (project != null) {
            output.put("projectFound", true);
            output.put("projectId", project.getId());
            output.put("projectCode", project.getProjectCode());
            output.put("projectName", project.getProjectName());
            putIfPresent(output, "region", project.getRegion());
            putIfPresent(output, "batch", project.getBatch());
            putIfPresent(output, "unit", project.getUnit());
            putIfPresent(output, "projectType", project.getProjectType());
            putIfPresent(output, "fundField", project.getFundField());
        } else {
            output.put("projectFound", false);
            output.put("message", projectId == null && projectCode == null
                    ? "入参未提供项目标识，按无项目上下文执行"
                    : "入参项目在项目库中不存在：" + (projectId == null ? projectCode : projectId));
        }
        List<Map<String, Object>> files = NodeSupport.files(input);
        output.put("files", files);
        output.put("fileCount", files.size());
        return output;
    }

    private void putIfPresent(Map<String, Object> target, String key, Object value) {
        String text = NodeSupport.text(value);
        if (text != null) {
            target.put(key, text);
        }
    }
}
