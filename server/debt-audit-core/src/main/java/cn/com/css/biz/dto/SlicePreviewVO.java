package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

/**
 * 切片试算结果（T11-04）：片段统计与前若干条片段预览，便于调参对比，不落库。
 */
@Data
public class SlicePreviewVO {

    /** 切片来源：DOC 按文档正文 / TEXT 按粘贴正文 */
    private String source;
    private String docName;

    private Integer chunkSize;
    private Integer overlap;
    private Integer sectionMax;
    private Integer tableMax;
    private Boolean headingDetect;

    private Integer total;
    private Integer textCount;
    private Integer tableCount;
    private Integer sectionCount;
    private Integer minChars;
    private Integer maxChars;
    private Integer avgChars;
    /** 预览条数超过上限时为 true，仅展示前若干条 */
    private Boolean truncated;
    private List<SlicePreviewItemVO> items;
    private String notice;
}
