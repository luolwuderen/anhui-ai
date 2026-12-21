package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 工作流发布版本快照：发布与回滚共用，version_no 按流程单调递增。
 */
@Data
@TableName("biz_workflow_version")
public class BizWorkflowVersion {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long workflowId;
    private Integer versionNo;
    /** 快照 JSON：编排模式、名称、说明、失败策略、图形定义与步骤 */
    private String snapshotJson;
    private String operator;
    private String remark;
    private LocalDateTime createTime;
}
