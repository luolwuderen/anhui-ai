package cn.com.css.biz.dto;

import lombok.Data;

/**
 * 执行记录 · 项目结果。
 */
@Data
public class ExecRecordProjectVO {

    private Long projectId;
    private String projectCode;
    private String projectName;
    private String projectType;
    private Integer materialCompleteness;
    private String status;
    private String reviewStatus;
}
