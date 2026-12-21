package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 提示词草稿保存请求（T11-03）：新建时必填场景与变体，修改时场景与变体不可变更。
 */
@Data
public class AiPromptSaveRequest {

    @Size(max = 32, message = "场景编码不合法")
    private String scene;

    @Size(max = 20, message = "变体编码不合法")
    private String variant;

    @NotBlank(message = "请填写系统提示词")
    @Size(max = 4000, message = "系统提示词不能超过 4000 字")
    private String systemPrompt;

    @NotBlank(message = "请填写用户提示词模板")
    @Size(max = 4000, message = "用户提示词模板不能超过 4000 字")
    private String userTemplate;

    @Size(max = 300, message = "备注不能超过 300 字")
    private String remark;
}
