package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ProjectVO {

    private Long id;
    private String projectCode;
    private String projectName;
    private String region;
    private String regionCode;
    private String batch;
    private String unit;
    private String projectType;
    private String fundField;
    private BigDecimal applyAmount;
    private Integer materialCompleteness;
    private String bondTerm;
}
