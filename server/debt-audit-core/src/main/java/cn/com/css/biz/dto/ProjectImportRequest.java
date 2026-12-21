package cn.com.css.biz.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.List;

@Data
public class ProjectImportRequest {

    /** DEBT：一体化债务模块候选项目；EXCEL：Excel 清单 */
    @NotBlank(message = "请选择数据来源")
    private String source;

    @Valid
    private List<ProjectImportRow> projects;
}
