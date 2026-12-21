package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class DocClassifyVO {

    private String docType;
    private String docTypeName;
    private BigDecimal confidence;
    /** MODEL 小模型 / RULE 本地规则 */
    private String method;
    /** 置信度低于阈值或材料类型无法判定时为 true，转人工指定 */
    private boolean manualRequired;
    private String notice;
}
