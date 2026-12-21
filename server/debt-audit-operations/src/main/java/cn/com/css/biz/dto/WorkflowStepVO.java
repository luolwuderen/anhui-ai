package cn.com.css.biz.dto;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 步骤编排中的单个步骤：节点编码、名称、顺序、启用条件、失败策略、节点配置与画布坐标。
 */
@Data
public class WorkflowStepVO {

    private Long id;
    private String nodeCode;
    private String nodeName;
    /** 执行顺序，保存时按列表顺序归一为 10、20、30… */
    private Integer stepOrder;
    private String enabledWhen;
    private String policy;
    private Map<String, Object> config = new LinkedHashMap<>();
    private Integer layoutX;
    private Integer layoutY;
}
