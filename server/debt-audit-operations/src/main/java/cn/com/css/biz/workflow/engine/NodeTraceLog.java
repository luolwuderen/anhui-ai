package cn.com.css.biz.workflow.engine;

import lombok.Data;

/**
 * 节点执行日志：记录重试、分支路由与失败原因，供节点级追踪视图展示。
 */
@Data
public class NodeTraceLog {

    public static final String INFO = "INFO";
    public static final String WARN = "WARN";
    public static final String ERROR = "ERROR";

    private long epochMs;
    private String level;
    private String message;

    public NodeTraceLog() {
    }

    public NodeTraceLog(String level, String message) {
        this.epochMs = System.currentTimeMillis();
        this.level = level;
        this.message = message;
    }
}
