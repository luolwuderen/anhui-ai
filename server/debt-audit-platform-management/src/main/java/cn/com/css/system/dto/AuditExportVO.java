package cn.com.css.system.dto;

import lombok.Data;

/**
 * 导出记录：前端展示范围、条件摘要、条数与操作人，并支持按原条件重新导出。
 */
@Data
public class AuditExportVO {

    private Long id;
    private String scope;
    private String scopeLabel;
    private String keyword;
    private String module;
    private String username;
    private String result;
    private String startDate;
    private String endDate;
    private Integer rowCount;
    private String fileName;
    private String operator;
    private String createTime;
    private String conditionText;
}
