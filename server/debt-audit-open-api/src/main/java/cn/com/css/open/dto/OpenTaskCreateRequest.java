package cn.com.css.open.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 开放接口创建审核任务请求（T11-13）：落为草稿任务，由平台侧确认后发布执行。
 * requestId 为调用方幂等键，同一应用重复提交返回首次创建的任务。
 */
@Data
public class OpenTaskCreateRequest {

    @NotBlank(message = "请填写任务名称")
    @Size(max = 100, message = "任务名称不超过 100 个字符")
    private String name;

    @Size(max = 64, message = "批次不超过 64 个字符")
    private String batch;

    @NotEmpty(message = "请至少选择一个项目")
    @Size(max = 200, message = "单次最多选择 200 个项目")
    private List<Long> projectIds;

    @Size(max = 255, message = "备注不超过 255 个字符")
    private String remark;

    @Size(max = 64, message = "requestId 不超过 64 个字符")
    private String requestId;
}
