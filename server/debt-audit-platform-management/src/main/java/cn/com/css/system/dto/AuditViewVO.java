package cn.com.css.system.dto;

import lombok.Data;

/**
 * 检索视图：前端一键还原筛选条件，条件摘要由服务端拼装。
 */
@Data
public class AuditViewVO {

    private Long id;
    private String name;
    private String keyword;
    private String module;
    private String username;
    private String result;
    private String startDate;
    private String endDate;
    private Boolean defaultView;
    private String createBy;
    private String createTime;
    private String updateTime;
    private String conditionText;
}
