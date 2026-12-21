package cn.com.css.biz.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 步骤编排节点目录项：节点编码、显示名、用途、默认失败策略、依赖与产出的上下文键。
 */
@Data
public class WorkflowNodeSpecVO {

    private String code;
    private String name;
    private String description;
    private String defaultPolicy;
    /** 执行前必须存在的上下文键 */
    private List<String> consumes = new ArrayList<>();
    /** 执行后写入的上下文键 */
    private List<String> produces = new ArrayList<>();
    /** 可选失败策略 */
    private List<String> policies = new ArrayList<>();
    /** 启用条件示例，按 consumes 生成 hasKey 表达式 */
    private List<String> conditionExamples = new ArrayList<>();
}
