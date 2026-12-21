package cn.com.css.biz.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 步骤编排保存请求：按列表顺序执行，服务端统一归一排序号。
 */
@Data
public class WorkflowStepSaveRequest {

    private List<WorkflowStepVO> steps = new ArrayList<>();
    private String changeNote;
}
