package cn.com.css.biz.workflow.dsl;

import java.util.Set;

/**
 * 编排 DSL 节点类型：与原型节点库保持一致，另增子流程节点。
 */
public final class WorkflowNodeTypes {

    public static final String INPUT = "input";
    public static final String FILE = "file";
    public static final String FORMAT = "fmt";
    public static final String OCR = "ocr";
    public static final String PARSE = "parse";
    public static final String KB = "kb";
    public static final String RAG = "rag";
    public static final String RAG_QUERY = "ragq";
    public static final String EXTRACT = "extract";
    public static final String AI = "ai";
    public static final String RULE = "rule";
    public static final String EXPERT = "expert";
    public static final String COND = "cond";
    public static final String FORK = "fork";
    public static final String AGG = "agg";
    public static final String OUTPUT = "output";
    public static final String SUBFLOW = "subflow";
    public static final String DIFY = "dify";
    /** 通用集成/转换节点，能力与 Dify 常用节点对齐。 */
    public static final String HTTP = "http";
    public static final String TEMPLATE = "template";
    public static final String AGGREGATOR = "aggregator";
    public static final String ASSIGNER = "assigner";
    public static final String LIST_OPERATOR = "listop";

    /** 业务节点：由节点处理器执行，引擎只负责调度。 */
    public static final Set<String> BUSINESS = Set.of(
            INPUT, FILE, FORMAT, OCR, PARSE, KB, RAG, RAG_QUERY, EXTRACT, AI, RULE, EXPERT, AGG, OUTPUT, DIFY,
            HTTP, TEMPLATE, AGGREGATOR, ASSIGNER, LIST_OPERATOR);

    /** 控制节点：由引擎直接执行。 */
    public static final Set<String> CONTROL = Set.of(COND, FORK, SUBFLOW);

    public static final Set<String> ALL = Set.of(
            INPUT, FILE, FORMAT, OCR, PARSE, KB, RAG, RAG_QUERY, EXTRACT, AI, RULE, EXPERT,
            COND, FORK, AGG, OUTPUT, SUBFLOW, DIFY,
            HTTP, TEMPLATE, AGGREGATOR, ASSIGNER, LIST_OPERATOR);

    private WorkflowNodeTypes() {
    }
}
