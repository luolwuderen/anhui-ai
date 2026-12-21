package cn.com.css.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class TenantRequest {

    @NotBlank(message = "租户编码不能为空")
    @Pattern(regexp = "[A-Za-z0-9_]+", message = "租户编码只能包含字母、数字与下划线")
    private String tenantCode;

    @NotBlank(message = "租户名称不能为空")
    @Size(max = 100, message = "租户名称不能超过 100 个字符")
    private String tenantName;

    private Integer status;

    @Size(max = 255, message = "备注不能超过 255 个字符")
    private String remark;
}
