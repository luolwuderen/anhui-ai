package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_kb_doc")
public class BizKbDoc {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_INDEXED = "INDEXED";
    public static final String STATUS_FAILED = "FAILED";

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long libId;
    private String docName;
    private String fileType;
    private String fileSize;
    private Integer pageCount;
    private Integer chunkCount;
    /** 最近一次入库生效的片段长度与重叠字符（T11-04） */
    private Integer chunkSize;
    private Integer chunkOverlap;
    /** 原始文本（切片来源）：文本类上传直接入库，或由解析服务/运维回填 */
    private String contentText;
    /** 索引方式：VECTOR 已向量化 / KEYWORD 仅关键词（未接入向量服务） */
    private String indexMethod;
    /** 切片来源：TEXT 真实文本 / TEMPLATE 无文本时的模板占位切片 */
    private String sliceSource;
    private String status;
    private String sourceType;
    private String uploader;
    private String failReason;
    private LocalDateTime createTime;
    private LocalDateTime indexTime;
}
