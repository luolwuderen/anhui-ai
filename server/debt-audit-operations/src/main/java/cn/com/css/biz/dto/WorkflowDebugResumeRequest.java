package cn.com.css.biz.dto;

import lombok.Data;

/**
 * 调试继续执行请求：指定暂停中的调试会话运行记录。
 */
@Data
public class WorkflowDebugResumeRequest {

    private Long runId;
}
