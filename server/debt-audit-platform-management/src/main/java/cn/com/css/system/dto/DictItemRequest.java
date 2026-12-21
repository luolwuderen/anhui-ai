package cn.com.css.system.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class DictItemRequest {

    @NotBlank(message = "字典分类不能为空")
    private String typeCode;

    @NotBlank(message = "字典项编码不能为空")
    private String code;

    @NotBlank(message = "字典项名称不能为空")
    private String name;

    private Integer sort;

    private Integer status;

    private String remark;
}
