package cn.com.css.biz.dto;

import lombok.Data;

@Data
public class KbSearchResultVO {

    private Long docId;
    private String docName;
    private String libName;
    private Integer pageNo;
    private String section;
    private String content;
    /** 融合得分（0~1） */
    private Double score;
    /** 向量分（0~1），未接入向量服务时为空 */
    private Double vectorScore;
    /** 关键词分（0~1） */
    private Double keywordScore;
    /** 检索方式：HYBRID 向量+关键词 / VECTOR 仅向量 / KEYWORD 仅关键词 */
    private String method;
}
