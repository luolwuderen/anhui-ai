package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class SynonymTrialRequest {

    @NotBlank(message = "请输入原文片段")
    private String text;
}
