package cn.com.css.biz.dto;

import lombok.Data;

/**
 * 人工复核页可展示的审核项结论要素。
 */
@Data
public class ReviewConclusionElemVO {

    private String code;
    private String name;
    private String elemType;
}
