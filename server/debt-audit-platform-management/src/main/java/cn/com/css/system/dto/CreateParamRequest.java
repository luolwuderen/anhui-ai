package cn.com.css.system.dto;

import lombok.Data;

/**
 * 新增参数请求：参数键/名称/分类/类型必填，值与默认值按类型校验。
 */
@Data
public class CreateParamRequest {

    private String paramKey;
    private String paramName;
    private String paramValue;
    private String defaultValue;
    private String paramType;
    private String category;
    private String remark;
}
