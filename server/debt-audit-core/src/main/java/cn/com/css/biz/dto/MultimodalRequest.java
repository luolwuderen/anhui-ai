package cn.com.css.biz.dto;

import lombok.Data;

@Data
public class MultimodalRequest {

    /** 图表页/章面图片地址（http/https 或 data URL） */
    private String imageUrl;

    /** 期望抽取的字段说明，如“总投资、建设内容、资本金比例” */
    private String prompt;

    /** 章面文字（OCR 结果），与申报单位比对 */
    private String headerText;

    /** 申报单位名称，用于章面比对 */
    private String declaredUnit;
}
