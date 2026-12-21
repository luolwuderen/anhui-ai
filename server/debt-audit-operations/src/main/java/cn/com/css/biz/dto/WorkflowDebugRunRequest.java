package cn.com.css.biz.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 断点调试运行请求：样例入参与断点节点集合。
 */
@Data
public class WorkflowDebugRunRequest {

    private Map<String, Object> input = new LinkedHashMap<>();
    private List<String> breakpoints = new ArrayList<>();
}
