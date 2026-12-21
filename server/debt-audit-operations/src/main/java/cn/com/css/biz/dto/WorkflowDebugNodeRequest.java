package cn.com.css.biz.dto;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 单节点调试请求：指定节点与模拟入参。
 */
@Data
public class WorkflowDebugNodeRequest {

    private String nodeId;
    private Map<String, Object> input = new LinkedHashMap<>();
}
