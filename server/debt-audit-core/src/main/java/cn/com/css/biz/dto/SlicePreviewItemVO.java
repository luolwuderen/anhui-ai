package cn.com.css.biz.dto;

import lombok.Data;

/**
 * 切片试算的单条片段（T11-04）：标注章节、类型与字数，内容按预览长度截断。
 */
@Data
public class SlicePreviewItemVO {

    private Integer chunkNo;
    private Integer pageNo;
    private String section;
    /** TEXT 正文 / TABLE 表格 */
    private String type;
    private String typeName;
    private Integer charCount;
    private String content;
    private Boolean truncated;
}
