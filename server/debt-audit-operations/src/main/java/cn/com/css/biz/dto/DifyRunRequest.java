package cn.com.css.biz.dto;

import lombok.Data;

import java.util.Map;

/**
 * Dify 试运行入参：workflowId 用于把运行记录挂到本地流程上，可为空。
 */
@Data
public class DifyRunRequest {

    private Long workflowId;
    private Map<String, Object> inputs;
}
