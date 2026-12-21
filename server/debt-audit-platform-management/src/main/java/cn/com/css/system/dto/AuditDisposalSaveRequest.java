package cn.com.css.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 登记对象核查处置：模块 + 对象定位唯一记录，状态必填且限定三种，说明可为空。
 */
@Data
public class AuditDisposalSaveRequest {

    @NotBlank(message = "操作对象不能为空")
    private String module;

    @NotBlank(message = "操作对象不能为空")
    private String target;

    @NotBlank(message = "处置状态不能为空")
    private String status;

    @Size(max = 255, message = "处置说明最多 255 个字符")
    private String remark;
}
