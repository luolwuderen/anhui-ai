package cn.com.css.system.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ChangePasswordRequest {

    @NotBlank(message = "原口令不能为空")
    private String oldPassword;

    @NotBlank(message = "新口令不能为空")
    private String newPassword;
}
