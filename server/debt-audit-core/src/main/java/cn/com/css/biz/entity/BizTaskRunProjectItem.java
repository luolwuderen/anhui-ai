package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_task_run_project_item")
public class BizTaskRunProjectItem {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long runProjectId;
    private Long runId;
    private Long taskId;
    private Long projectId;
    private String dim;
    private String ruleCode;
    private String ruleDesc;
    private String riskLevel;
    private String conclusion;
    private String basis;
    private String hint;
    private String summary;
    private String locationFile;
    private String locationField;
    private String confirmResult;
    private String confirmOpinion;
    private Integer confirmed;
    private String confirmBy;
    private LocalDateTime confirmTime;
    private Integer sort;
}
