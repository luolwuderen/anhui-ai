package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识库检索结果缓存（T11-05）：L2 持久层，L1 为进程内同名缓存。
 * 索引或文档变更时按知识库维度失效，避免返回过期片段。
 */
@Data
@TableName("biz_kb_search_cache")
public class BizKbSearchCache {

    @TableId(type = IdType.AUTO)
    private Long id;
    /** SHA-256(知识库 | TopK | 向量模型 | 规范化查询) */
    private String cacheKey;
    /** 知识库 ID，为空表示跨库检索 */
    private Long libId;
    private Integer topK;
    private String queryText;
    /** HYBRID / KEYWORD */
    private String method;
    /** 查询向量模型，未接入向量服务时为空 */
    private String embedModel;
    /** 检索结果快照（KbSearchResultVO 列表 JSON） */
    private String resultJson;
    private Integer hitCount;
    private LocalDateTime createTime;
    private LocalDateTime lastHitTime;
    private LocalDateTime expireTime;
}
