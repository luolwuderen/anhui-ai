package cn.com.css.system.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 发起发布申请：提交后进入待复核，由安全管理员复核后执行升级。
 */
@Data
public class ReleasePublishRequest {

    @NotBlank(message = "请填写版本号")
    private String version;

    private String env;

    @NotBlank(message = "请填写变更内容")
    private String content;
}
