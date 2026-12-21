package cn.com.css.biz.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 步骤编排校验结果：错误阻止保存/发布，警告提示依赖顺序等可优化项。
 */
@Data
public class WorkflowStepValidationVO {

    private boolean valid;
    private List<String> errors = new ArrayList<>();
    private List<String> warnings = new ArrayList<>();
}
