package cn.com.css.biz.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class TaskVO {

    private Long id;
    private String name;
    private String batch;
    private String execMode;
    private String publishStatus;
    private String execStatus;
    private Integer projectCount;
    private String execRound;
    private Long workflowId;
    private LocalDateTime createTime;

    /** 从 configJson.scope.region 解析，供任务列表展示区划列。 */
    private String region;

    /** 从 configJson.scope.regionCode 解析，供区划树回显与后续分配流转使用。 */
    private String regionCode;

    /** 审核层级：CITY 地市 / PROVINCE 省厅，存于 configJson.auditTier。 */
    private String auditTier;

    /** 相对最近一轮执行新增到任务中的项目数；无执行轮次时为空。 */
    private Integer addedCount;

    /** 相对最近一轮执行被移出任务清单的项目数；无执行轮次时为空。 */
    private Integer removedCount;

    @JsonIgnore
    private String configJson;
}
