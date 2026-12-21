package cn.com.css.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class CreateUserRequest {

    @NotBlank(message = "账号不能为空")
    @Pattern(regexp = "^[A-Za-z][A-Za-z0-9_]{2,19}$",
            message = "账号需以字母开头，3-20 位字母、数字或下划线")
    private String username;

    @NotBlank(message = "姓名不能为空")
    private String realName;

    @NotNull(message = "部门不能为空")
    private Long deptId;

    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;
}
