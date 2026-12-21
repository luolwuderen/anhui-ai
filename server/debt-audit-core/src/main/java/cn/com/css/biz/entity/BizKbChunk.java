package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_kb_chunk")
public class BizKbChunk {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long docId;
    private Long libId;
    private Integer chunkNo;
    private Integer pageNo;
    private String section;
    /** 片段类型：TEXT 正文 / TABLE 表格块（T11-04） */
    private String chunkType;
    private String content;
    /** 片段字数（T11-04） */
    private Integer charCount;
    /** 片段向量（JSON 数组），未接入向量服务时为空 */
    private String embedding;
    /** 向量模型标识，便于模型切换后重建 */
    private String embedModel;
    private LocalDateTime createTime;
}
