package cn.com.css.biz.dto;

import lombok.Data;

/**
 * 绑定已有 Dify 应用的请求；appId/apiKey 均为空时由后端自动创建 Dify Workflow App 与 Key。
 */
@Data
public class WorkflowDifyBindRequest {

    private String appId;
    private String apiKey;
}
