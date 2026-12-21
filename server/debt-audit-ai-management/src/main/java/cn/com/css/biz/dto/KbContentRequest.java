package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 回填知识库文档正文（供文档解析服务或运维导入使用）。
 */
@Data
public class KbContentRequest {

    @NotBlank(message = "请提供文档正文内容")
    private String content;
}
