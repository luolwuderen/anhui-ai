package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * RAG 评测问题集（T11-01）：检索问题 + 期望要点 + 标准出处文档。
 */
@Data
@TableName("biz_rag_eval_case")
public class BizRagEvalCase {

    public static final String STATUS_ENABLED = "ENABLED";
    public static final String STATUS_DISABLED = "DISABLED";

    @TableId(type = IdType.AUTO)
    private Long id;
    /** 限定知识库，为空表示全库检索 */
    private Long libId;
    private String question;
    /** 期望要点，多个用 | 分隔 */
    private String expectedKeywords;
    /** 标准出处文档 ID，为空则不参与引用准确率 */
    private Long expectedDocId;
    private Integer topK;
    private String status;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
