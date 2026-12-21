package cn.com.css.biz.dto;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 工作流试运行请求。
 */
@Data
public class WorkflowRunRequest {

    private Map<String, Object> input = new LinkedHashMap<>();

    private String triggerType;
}
