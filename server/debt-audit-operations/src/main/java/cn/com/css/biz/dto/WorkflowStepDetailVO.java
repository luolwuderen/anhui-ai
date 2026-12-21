package cn.com.css.biz.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 步骤编排详情：当前编排模式、步骤列表与校验结果。
 */
@Data
public class WorkflowStepDetailVO {

    private Long workflowId;
    /** DAG（图形编排）/ STEP（有序步骤编排） */
    private String pipelineMode;
    private List<WorkflowStepVO> steps = new ArrayList<>();
    private WorkflowStepValidationVO validation = new WorkflowStepValidationVO();
    /** 由图形定义转换为步骤时的提示（仅转换预览返回） */
    private List<String> conversionWarnings = new ArrayList<>();
}
