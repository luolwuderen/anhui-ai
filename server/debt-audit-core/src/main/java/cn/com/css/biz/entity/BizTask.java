package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_task")
public class BizTask {

    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_PUBLISHED = "PUBLISHED";
    public static final String STATUS_DISABLED = "DISABLED";

    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String batch;
    private String execMode;
    private String publishStatus;
    private String execStatus;
    private Integer projectCount;
    private String execRound;
    private Long deptId;
    private Long createBy;
    /** 执行工作流；为空表示走内置执行器（历史行为） */
    private Long workflowId;
    private String remark;
    private String configJson;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
