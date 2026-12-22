package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class FlowActionRequest {

    @NotNull(message = "任务 ID 不能为空")
    private Long taskId;

    @NotNull(message = "项目 ID 不能为空")
    private Long projectId;

    @Size(max = 500, message = "流转意见不能超过 500 字")
    private String comment;
}
