package cn.com.css.biz.dto;

import lombok.Data;

import java.util.Map;

/**
 * Dify 试运行入参：workflowId 用于把运行记录挂到本地流程上，可为空。
 */
@Data
public class DifyRunRequest {

    private Long workflowId;
    /** 内部任务桥接使用：业务关联类型；手工试运行可为空。 */
    private String bizType;
    /** 内部任务桥接使用：业务关联 ID。 */
    private Long bizId;
    private Map<String, Object> inputs;
}
