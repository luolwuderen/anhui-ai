package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 项目导入行（债务模块候选项目 / Excel 解析结果共用）
 */
@Data
public class ProjectImportRow {

    private String projectCode;
    private String projectName;
    private String region;
    private String regionCode;
    private String batch;
    private String unit;
    private String projectType;
    private String fundField;
    private BigDecimal applyAmount;
    /** 可选：债券期限文本，例如 20 年（含建设期 2 年）。 */
    private String bondTerm;
    private Boolean valid = true;
    private String reason;
}
