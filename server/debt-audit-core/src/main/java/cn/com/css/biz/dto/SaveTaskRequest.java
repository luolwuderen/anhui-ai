package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class SaveTaskRequest {

    @NotBlank(message = "任务名称不能为空")
    private String name;

    private String batch;

    @Pattern(regexp = "MANUAL|TIMER|AUTO", message = "执行方式不正确")
    private String execMode = "MANUAL";

    private String remark;

    private String configJson;

    /** 执行工作流；为空表示走内置执行器 */
    private Long workflowId;

    private List<Long> projectIds = new ArrayList<>();
}
