package cn.com.css.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 用户授权请求（账号 → 角色）：授权事由为审计留痕必填项。
 */
@Data
public class UserAuthorizeRequest {

    @NotNull(message = "请选择要授予的角色")
    private Long roleId;

    /** 有效期：PERMANENT 长期有效 / ONE_YEAR / HALF_YEAR / QUARTER */
    private String expireType;

    @NotBlank(message = "请填写授权事由")
    private String reason;
}
