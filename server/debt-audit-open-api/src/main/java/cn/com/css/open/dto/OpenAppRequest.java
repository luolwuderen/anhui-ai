package cn.com.css.open.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 开放应用维护请求（T11-13）。
 */
@Data
public class OpenAppRequest {

    @NotBlank(message = "请填写应用名称")
    @Size(max = 100, message = "应用名称不超过 100 个字符")
    private String appName;

    @NotNull(message = "请选择绑定租户")
    private Long tenantId;

    @Min(value = 0, message = "状态取值不合法")
    @Max(value = 1, message = "状态取值不合法")
    private Integer status;

    /** 每个限流窗口允许的请求数，空表示按参数默认值 */
    @Min(value = 1, message = "限流额度至少为 1")
    @Max(value = 10000, message = "限流额度不超过 10000")
    private Integer rateLimitQps;

    @Size(max = 255, message = "备注不超过 255 个字符")
    private String remark;
}
