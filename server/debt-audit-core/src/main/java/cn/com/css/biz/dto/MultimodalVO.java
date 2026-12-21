package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

@Data
public class MultimodalVO {

    /** 图表页关键字段抽取结果 */
    private Map<String, String> fields = new LinkedHashMap<>();
    private BigDecimal confidence;
    /** MODEL 多模态模型 / MANUAL 未部署或低置信转人工 */
    private String method;
    private boolean manualRequired;
    /** 章面文字与申报单位是否一致，未提供比对信息时为空 */
    private Boolean headerMatched;
    private BigDecimal headerScore;
    private String notice;
}
