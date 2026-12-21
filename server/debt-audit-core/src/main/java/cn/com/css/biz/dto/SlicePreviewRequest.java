package cn.com.css.biz.dto;

import lombok.Data;

/**
 * 切片试算请求（T11-04）：按文档或粘贴正文预览切片结果。
 * 参数为空时取当前生效值，填写仅用于本次试算，不落库、不影响正式索引。
 */
@Data
public class SlicePreviewRequest {

    private Long docId;
    private String content;
    private Integer chunkSize;
    private Integer overlap;
    private Integer sectionMax;
    private Integer tableMax;
    private Boolean headingDetect;
}
