package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ParseCreateRequest {

    @NotNull(message = "请选择项目")
    private Long projectId;

    @NotBlank(message = "请选择解析材料")
    private String fileName;

    /** 文件访问地址：接入真实解析服务时必填；未接入时可为空，走本地兜底 */
    private String fileUrl;
}
