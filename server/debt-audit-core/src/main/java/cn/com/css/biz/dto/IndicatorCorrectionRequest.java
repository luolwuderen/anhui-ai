package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class IndicatorCorrectionRequest {

    @NotBlank(message = "修正后的指标值不能为空")
    private String value;
    private String reason;
}
