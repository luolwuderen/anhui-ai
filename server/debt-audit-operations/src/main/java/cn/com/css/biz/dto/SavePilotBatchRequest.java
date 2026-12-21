package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class SavePilotBatchRequest {

    @NotBlank(message = "批次名称不能为空")
    private String name;

    private String batchName;

    @NotNull(message = "请选择关联任务")
    private Long taskId;

    private List<Long> projectIds = new ArrayList<>();

    private String remark;
}
