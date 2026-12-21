package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class IndicatorSaveRequest {

    /** 1=一级分类，2=二级指标 */
    private Integer level = 2;
    private Long parentId;
    private String code;
    @NotBlank(message = "指标名称不能为空")
    private String name;
    private String extractMode;
    private String status;
    private String fragmentMode;
    private String promptSegment;
    private String promptExtract;
    private String fieldName;
    private String sqlText;
    private String remark;
}
