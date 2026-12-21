package cn.com.css.biz.dto;

import cn.com.css.biz.workflow.dsl.WorkflowEdge;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 工作流保存与校验请求。
 */
@Data
public class WorkflowSaveRequest {

    /** 流程 ID：校验已保存流程时可选传入，用于子流程自引用检查 */
    private Long id;

    private String name;

    private String description;

    private String failStrategy;

    private List<WorkflowNode> nodes = new ArrayList<>();

    private List<WorkflowEdge> edges = new ArrayList<>();

    private String changeNote;
}
