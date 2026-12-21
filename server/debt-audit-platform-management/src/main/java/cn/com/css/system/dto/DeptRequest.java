package cn.com.css.system.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 组织机构（机关 / 部门）维护请求。
 */
@Data
public class DeptRequest {

    private Long parentId;

    @NotBlank(message = "请填写名称")
    private String name;

    @NotBlank(message = "请填写编码")
    private String code;

    /** ORG 机关 / DEPT 部门，缺省按部门处理 */
    private String deptType;

    private String leader;
}
