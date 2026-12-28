package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 工作流与 Dify 应用的绑定信息（不包含 API Key 或密文）。
 */
@Data
public class WorkflowDifyBindingVO {

    private Long workflowId;
    private String engineType;
    private String appId;
    private String embedUrl;
    private Boolean ready;
    private LocalDateTime boundTime;
}
