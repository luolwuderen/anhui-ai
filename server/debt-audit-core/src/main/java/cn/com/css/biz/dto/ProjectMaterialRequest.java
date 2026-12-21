package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** 申报材料登记请求。 */
@Data
public class ProjectMaterialRequest {

    @NotBlank(message = "材料名称不能为空")
    private String fileName;

    private String fileSize;

    /** 是否必传：1 必传，0 选传，缺省选传 */
    private Integer requiredFlag;
}
