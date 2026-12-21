package cn.com.css.system.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 自定义异常规则保存请求：新增与更新共用，id 为空表示新增。
 */
@Data
public class AuditRuleSaveRequest {

    private Long id;

    @NotBlank(message = "规则名称不能为空")
    @Size(max = 64, message = "规则名称不能超过 64 个字符")
    private String name;

    @NotBlank(message = "指标不能为空")
    private String metric;

    @NotBlank(message = "比较符不能为空")
    private String comparator;

    @NotNull(message = "阈值不能为空")
    @DecimalMin(value = "0", message = "阈值不能为负数")
    private BigDecimal threshold;

    private Boolean enabled;
}
