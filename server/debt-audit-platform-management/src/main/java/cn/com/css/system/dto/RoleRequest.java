package cn.com.css.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class RoleRequest {

    @NotBlank(message = "角色编码不能为空")
    @Pattern(regexp = "[A-Za-z0-9_]+", message = "角色编码只能包含字母、数字与下划线")
    private String code;

    @NotBlank(message = "角色名称不能为空")
    private String name;

    private String dataScope;

    private Integer status;

    private String remark;
}
