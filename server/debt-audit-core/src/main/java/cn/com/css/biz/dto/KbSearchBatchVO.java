package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

/**
 * 批量检索汇总（T11-05）：总条数、去重后条数、缓存命中与本次计算条数。
 */
@Data
public class KbSearchBatchVO {

    private Integer total;
    private Integer unique;
    private Integer cacheHits;
    private Integer computed;
    private Long elapsedMs;
    private List<KbSearchBatchItemVO> items;
}
