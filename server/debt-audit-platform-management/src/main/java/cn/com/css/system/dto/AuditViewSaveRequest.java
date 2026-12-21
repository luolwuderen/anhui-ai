package cn.com.css.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 保存检索视图：条件允许为空，名称必填且全局唯一。
 */
@Data
public class AuditViewSaveRequest {

    @NotBlank(message = "视图名称不能为空")
    @Size(max = 32, message = "视图名称最多 32 个字符")
    private String name;

    private String keyword;
    private String module;
    private String username;
    private String result;
    private String startDate;
    private String endDate;
    private Boolean defaultView;
}
