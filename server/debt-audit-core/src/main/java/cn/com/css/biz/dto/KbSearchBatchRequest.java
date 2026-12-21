package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

/**
 * 批量检索请求（T11-05）：一次提交多条查询，重复查询去重合并，
 * 未命中缓存的查询合并为一次向量化调用，降低外部调用与重复计算。
 */
@Data
public class KbSearchBatchRequest {

    /** 检索词列表，最多 20 条，空项忽略 */
    private List<String> queries;
    /** 限定知识库，为空表示跨库 */
    private Long libId;
    /** 召回条数，1—20，默认 5 */
    private Integer topK;
}
