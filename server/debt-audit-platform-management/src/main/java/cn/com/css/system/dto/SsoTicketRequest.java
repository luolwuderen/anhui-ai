package cn.com.css.system.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class SsoTicketRequest {

    @NotBlank(message = "演示账号不能为空")
    private String username;
}
