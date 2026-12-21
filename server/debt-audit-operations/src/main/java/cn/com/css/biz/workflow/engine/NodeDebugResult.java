package cn.com.css.biz.workflow.engine;

import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 单节点调试结果：节点追踪、输出与条件分支命中的出线。
 */
@Data
public class NodeDebugResult {

    private NodeTrace trace;
    private Map<String, Object> output = new LinkedHashMap<>();
    private List<String> routedEdges = new ArrayList<>();
}
