package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

/**
 * 按知识库批量重建切片结果（T11-04）：逐文档重建，失败不中断并回传失败文件。
 */
@Data
public class KbReindexVO {

    private Long libId;
    private String libName;
    private Integer total;
    private Integer success;
    private Integer failed;
    /** 无正文且未入库的二进制文档，跳过不生成模板占位片段 */
    private Integer skipped;
    private Integer chunkCount;
    private Long elapsedMs;
    private List<String> failedDocs;
}
