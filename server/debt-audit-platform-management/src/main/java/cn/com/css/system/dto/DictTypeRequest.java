package cn.com.css.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class DictTypeRequest {

    @NotBlank(message = "字典编码不能为空")
    @Pattern(regexp = "[a-z0-9_]+", message = "字典编码只能包含小写字母、数字与下划线")
    private String code;

    @NotBlank(message = "字典名称不能为空")
    private String name;

    private Integer status;
}
